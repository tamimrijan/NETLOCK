package com.netlock.firewall.firewall

/** Minimal parsed view of an IP packet read from the tunnel. Payload bytes are never stored. */
class PacketInfo(
    val version: Int,
    /** IANA protocol number of the transport header (6 = TCP, 17 = UDP), or -1 if unknown. */
    val protocol: Int,
    val src: ByteArray,
    val dst: ByteArray,
    val srcPort: Int,
    val dstPort: Int,
    /** Offset of the TCP/UDP header inside the packet buffer. */
    val l4Offset: Int,
    /** Length of the transport segment (header + data) in bytes. */
    val l4Length: Int,
    val tcpFlags: Int,
    val tcpSeq: Long,
    val tcpAck: Long,
    val tcpDataLength: Int,
) {
    val isTcp get() = protocol == Packets.PROTO_TCP
    val isUdp get() = protocol == Packets.PROTO_UDP
    val isTcpConnectAttempt get() = isTcp && tcpFlags and Packets.TCP_SYN != 0 && tcpFlags and Packets.TCP_ACK == 0
    val isDnsQuery get() = isUdp && dstPort == 53
}

/**
 * Pure IPv4/IPv6 + TCP/UDP helpers. Used to classify blocked traffic for statistics and to
 * answer blocked connection attempts immediately (TCP RST, cacheable DNS NXDOMAIN) so blocked apps fail
 * fast instead of retrying and wasting battery. No user data is inspected beyond headers.
 */
object Packets {
    const val PROTO_TCP = 6
    const val PROTO_UDP = 17
    const val TCP_FIN = 0x01
    const val TCP_SYN = 0x02
    const val TCP_RST = 0x04
    const val TCP_ACK = 0x10

    fun parse(buf: ByteArray, len: Int): PacketInfo? {
        if (len < 1) return null
        return when (buf[0].toInt() ushr 4 and 0xF) {
            4 -> parseV4(buf, len)
            6 -> parseV6(buf, len)
            else -> null
        }
    }

    private fun parseV4(b: ByteArray, len: Int): PacketInfo? {
        if (len < 20) return null
        val ihl = (b[0].toInt() and 0xF) * 4
        val total = u16(b, 2).coerceAtMost(len)
        if (ihl < 20 || total < ihl) return null
        val src = b.copyOfRange(12, 16)
        val dst = b.copyOfRange(16, 20)
        val fragOffset = u16(b, 6) and 0x1FFF
        val proto = b[9].toInt() and 0xFF
        if (fragOffset != 0) return unknown(4, src, dst)
        return transport(4, proto, src, dst, b, ihl, total - ihl)
    }

    private fun parseV6(b: ByteArray, len: Int): PacketInfo? {
        if (len < 40) return null
        val payload = u16(b, 4).coerceAtMost(len - 40)
        val next = b[6].toInt() and 0xFF
        val src = b.copyOfRange(8, 24)
        val dst = b.copyOfRange(24, 40)
        // Extension headers are not walked; such packets are still dropped, just counted as "other".
        return transport(6, next, src, dst, b, 40, payload)
    }

    private fun transport(v: Int, proto: Int, src: ByteArray, dst: ByteArray, b: ByteArray, off: Int, l4Len: Int): PacketInfo {
        return when {
            proto == PROTO_TCP && l4Len >= 20 -> {
                val dataOff = (b[off + 12].toInt() ushr 4 and 0xF) * 4
                PacketInfo(
                    v, proto, src, dst, u16(b, off), u16(b, off + 2), off, l4Len,
                    tcpFlags = b[off + 13].toInt() and 0xFF,
                    tcpSeq = u32(b, off + 4),
                    tcpAck = u32(b, off + 8),
                    tcpDataLength = (l4Len - dataOff).coerceAtLeast(0),
                )
            }
            proto == PROTO_UDP && l4Len >= 8 ->
                PacketInfo(v, proto, src, dst, u16(b, off), u16(b, off + 2), off, l4Len, 0, 0, 0, 0)
            else -> PacketInfo(v, proto, src, dst, 0, 0, off, l4Len, 0, 0, 0, 0)
        }
    }

    private fun unknown(v: Int, src: ByteArray, dst: ByteArray) =
        PacketInfo(v, -1, src, dst, 0, 0, 0, 0, 0, 0, 0, 0)

    /**
     * Builds a TCP reset answering [p] (RFC 9293 §3.10.7.1), or null if [p] itself is a reset.
     * The result travels back to the blocked app, which then sees "connection refused".
     */
    fun buildTcpReset(p: PacketInfo): ByteArray? {
        if (!p.isTcp || p.tcpFlags and TCP_RST != 0) return null
        val seq: Long
        val ack: Long
        val flags: Int
        if (p.tcpFlags and TCP_ACK != 0) {
            seq = p.tcpAck; ack = 0; flags = TCP_RST
        } else {
            var consumed = p.tcpDataLength.toLong()
            if (p.tcpFlags and TCP_SYN != 0) consumed++
            if (p.tcpFlags and TCP_FIN != 0) consumed++
            seq = 0; ack = (p.tcpSeq + consumed) and 0xFFFFFFFFL; flags = TCP_RST or TCP_ACK
        }
        val tcp = ByteArray(20)
        put16(tcp, 0, p.dstPort)
        put16(tcp, 2, p.srcPort)
        put32(tcp, 4, seq)
        put32(tcp, 8, ack)
        tcp[12] = (5 shl 4).toByte()
        tcp[13] = flags.toByte()
        // window, checksum, urgent pointer = 0
        return wrap(p, PROTO_TCP, tcp, checksumOffset = 16)
    }

    /**
     * Builds a negative DNS response for a blocked app's DNS query, or null if [buf] does not
     * hold a well-formed query. Only the question section is echoed back.
     */
    fun buildDnsBlocked(p: PacketInfo, buf: ByteArray): ByteArray? {
        if (!p.isDnsQuery) return null
        val dnsOff = p.l4Offset + 8
        val dnsLen = p.l4Length - 8
        if (dnsLen < 12 || dnsOff + dnsLen > buf.size) return null
        val flags1 = buf[dnsOff + 2].toInt() and 0xFF
        if (flags1 and 0x80 != 0) return null // already a response
        val qdCount = u16(buf, dnsOff + 4)
        val questionEnd = if (qdCount >= 1) questionEnd(buf, dnsOff + 12, dnsOff + dnsLen) else -1
        val hasQuestion = questionEnd > 0
        val questionLen = if (hasQuestion) questionEnd - dnsOff else 12
        // With a question we answer NXDOMAIN plus a root SOA in the authority section. Resolvers
        // (Android's DnsResolver, Chrome's built-in resolver) cache that negative answer for
        // NEGATIVE_TTL seconds (RFC 2308), so a blocked app stops re-asking. A bare REFUSED was
        // measured on Android 13 to trigger ~15 immediate retries per second.
        val bodyLen = questionLen + if (hasQuestion) SOA_RR.size else 0
        val udp = ByteArray(8 + bodyLen)
        System.arraycopy(buf, dnsOff, udp, 8, questionLen)
        val d = 8
        udp[d + 2] = (0x80 or (flags1 and 0x78) or (flags1 and 0x01)).toByte() // QR, opcode, RD
        udp[d + 3] = (0x80 or if (hasQuestion) 3 else 5).toByte() // RA, RCODE = NXDOMAIN (or REFUSED)
        put16(udp, d + 4, if (hasQuestion) 1 else 0)
        put16(udp, d + 6, 0)
        put16(udp, d + 8, if (hasQuestion) 1 else 0)
        put16(udp, d + 10, 0)
        if (hasQuestion) System.arraycopy(SOA_RR, 0, udp, 8 + questionLen, SOA_RR.size)
        put16(udp, 0, p.dstPort)
        put16(udp, 2, p.srcPort)
        put16(udp, 4, udp.size)
        return wrap(p, PROTO_UDP, udp, checksumOffset = 6)
    }

    const val NEGATIVE_TTL = 300

    /** Root-zone SOA resource record whose MINIMUM / TTL drive negative caching of blocked lookups. */
    private val SOA_RR: ByteArray = ByteArray(33).also { rr ->
        // NAME "." (0), TYPE SOA (6), CLASS IN (1), TTL, RDLENGTH 22
        rr[0] = 0; rr[1] = 0; rr[2] = 6; rr[3] = 0; rr[4] = 1
        put32(rr, 5, NEGATIVE_TTL.toLong())
        put16(rr, 9, 22)
        // RDATA: MNAME ".", RNAME ".", SERIAL, REFRESH, RETRY, EXPIRE, MINIMUM
        rr[11] = 0; rr[12] = 0
        put32(rr, 13, 1); put32(rr, 17, 3600); put32(rr, 21, 600); put32(rr, 25, 86400)
        put32(rr, 29, NEGATIVE_TTL.toLong())
    }

    /** Returns the offset just after the first DNS question, or -1 if malformed. */
    private fun questionEnd(b: ByteArray, start: Int, limit: Int): Int {
        var i = start
        var labels = 0
        while (i < limit) {
            val l = b[i].toInt() and 0xFF
            when {
                l == 0 -> { i += 1; break }
                l and 0xC0 == 0xC0 -> { i += 2; break }
                l and 0xC0 != 0 -> return -1
                else -> i += 1 + l
            }
            if (++labels > 127) return -1
        }
        i += 4 // QTYPE + QCLASS
        return if (i <= limit) i else -1
    }

    /** Wraps a transport segment in an IP header that swaps source and destination of [p]. */
    private fun wrap(p: PacketInfo, proto: Int, segment: ByteArray, checksumOffset: Int): ByteArray {
        val src = p.dst
        val dst = p.src
        segment[checksumOffset] = 0
        segment[checksumOffset + 1] = 0
        val sum = transportChecksum(src, dst, proto, segment)
        put16(segment, checksumOffset, if (proto == PROTO_UDP && sum == 0) 0xFFFF else sum)
        return if (p.version == 4) {
            val out = ByteArray(20 + segment.size)
            out[0] = 0x45
            put16(out, 2, out.size)
            put16(out, 6, 0x4000) // don't fragment
            out[8] = 64
            out[9] = proto.toByte()
            System.arraycopy(src, 0, out, 12, 4)
            System.arraycopy(dst, 0, out, 16, 4)
            put16(out, 10, checksum(out, 0, 20, 0))
            System.arraycopy(segment, 0, out, 20, segment.size)
            out
        } else {
            val out = ByteArray(40 + segment.size)
            out[0] = 0x60
            put16(out, 4, segment.size)
            out[6] = proto.toByte()
            out[7] = 64
            System.arraycopy(src, 0, out, 8, 16)
            System.arraycopy(dst, 0, out, 24, 16)
            System.arraycopy(segment, 0, out, 40, segment.size)
            out
        }
    }

    fun transportChecksum(src: ByteArray, dst: ByteArray, proto: Int, segment: ByteArray): Int {
        var sum = 0L
        sum += sumWords(src, 0, src.size)
        sum += sumWords(dst, 0, dst.size)
        sum += proto.toLong()
        sum += segment.size.toLong()
        sum += sumWords(segment, 0, segment.size)
        return fold(sum)
    }

    fun checksum(b: ByteArray, off: Int, len: Int, initial: Long): Int = fold(initial + sumWords(b, off, len))

    private fun sumWords(b: ByteArray, off: Int, len: Int): Long {
        var sum = 0L
        var i = off
        val end = off + len
        while (i + 1 < end) {
            sum += ((b[i].toInt() and 0xFF) shl 8 or (b[i + 1].toInt() and 0xFF)).toLong()
            i += 2
        }
        if (i < end) sum += ((b[i].toInt() and 0xFF) shl 8).toLong()
        return sum
    }

    private fun fold(s: Long): Int {
        var sum = s
        while (sum ushr 16 != 0L) sum = (sum and 0xFFFF) + (sum ushr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    fun u16(b: ByteArray, off: Int) = (b[off].toInt() and 0xFF) shl 8 or (b[off + 1].toInt() and 0xFF)
    fun u32(b: ByteArray, off: Int): Long = (u16(b, off).toLong() shl 16) or u16(b, off + 2).toLong()

    private fun put16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v ushr 8).toByte(); b[off + 1] = v.toByte()
    }

    private fun put32(b: ByteArray, off: Int, v: Long) {
        put16(b, off, (v ushr 16).toInt() and 0xFFFF); put16(b, off + 2, v.toInt() and 0xFFFF)
    }
}
