package com.netlock.firewall

import com.netlock.firewall.firewall.Packets
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketsTest {
    private val v4Src = byteArrayOf(10, 111, 222.toByte(), 1)
    private val v4Dst = byteArrayOf(93, 184.toByte(), 216.toByte(), 34)
    private val v6Src = ByteArray(16) { if (it == 0) 0xfd.toByte() else it.toByte() }
    private val v6Dst = ByteArray(16) { if (it == 0) 0x20 else (it * 7).toByte() }

    private fun tcpSyn(v6: Boolean, seq: Long = 0x01020304L): ByteArray {
        val tcp = ByteArray(20)
        tcp[0] = (51000 ushr 8).toByte(); tcp[1] = 51000.toByte() // src port
        tcp[2] = 1; tcp[3] = 0xBB.toByte() // dst port 443
        for (i in 0..3) tcp[4 + i] = (seq ushr (24 - 8 * i)).toByte()
        tcp[12] = 0x50
        tcp[13] = Packets.TCP_SYN.toByte()
        return ip(v6, Packets.PROTO_TCP, tcp)
    }

    private fun dnsQuery(v6: Boolean): ByteArray {
        // id 0x1234, RD, 1 question: example.com A IN, plus an EDNS OPT record that must not be echoed.
        val q = byteArrayOf(0x12, 0x34, 0x01, 0x00, 0, 1, 0, 0, 0, 0, 0, 1) +
            byteArrayOf(7) + "example".toByteArray() + byteArrayOf(3) + "com".toByteArray() + byteArrayOf(0, 0, 1, 0, 1) +
            byteArrayOf(0, 0, 41, 0x10, 0, 0, 0, 0, 0, 0, 0)
        val udp = ByteArray(8 + q.size)
        udp[0] = (40000 ushr 8).toByte(); udp[1] = 40000.toByte()
        udp[2] = 0; udp[3] = 53
        udp[4] = (udp.size ushr 8).toByte(); udp[5] = udp.size.toByte()
        System.arraycopy(q, 0, udp, 8, q.size)
        return ip(v6, Packets.PROTO_UDP, udp)
    }

    private fun ip(v6: Boolean, proto: Int, seg: ByteArray): ByteArray {
        return if (!v6) {
            val out = ByteArray(20 + seg.size)
            out[0] = 0x45
            out[2] = (out.size ushr 8).toByte(); out[3] = out.size.toByte()
            out[8] = 64; out[9] = proto.toByte()
            System.arraycopy(v4Src, 0, out, 12, 4); System.arraycopy(v4Dst, 0, out, 16, 4)
            System.arraycopy(seg, 0, out, 20, seg.size)
            out
        } else {
            val out = ByteArray(40 + seg.size)
            out[0] = 0x60
            out[4] = (seg.size ushr 8).toByte(); out[5] = seg.size.toByte()
            out[6] = proto.toByte(); out[7] = 64
            System.arraycopy(v6Src, 0, out, 8, 16); System.arraycopy(v6Dst, 0, out, 24, 16)
            System.arraycopy(seg, 0, out, 40, seg.size)
            out
        }
    }

    /** A valid checksum makes the folded one's-complement sum over the covered data zero. */
    private fun assertTransportChecksumValid(pkt: ByteArray, v6: Boolean, proto: Int) {
        val off = if (v6) 40 else 20
        val seg = pkt.copyOfRange(off, pkt.size)
        val src = if (v6) pkt.copyOfRange(8, 24) else pkt.copyOfRange(12, 16)
        val dst = if (v6) pkt.copyOfRange(24, 40) else pkt.copyOfRange(16, 20)
        assertEquals(0, Packets.transportChecksum(src, dst, proto, seg))
    }

    @Test
    fun parsesTcpSynV4() {
        val p = Packets.parse(tcpSyn(false), 40)!!
        assertEquals(4, p.version)
        assertTrue(p.isTcpConnectAttempt)
        assertEquals(51000, p.srcPort)
        assertEquals(443, p.dstPort)
        assertArrayEquals(v4Dst, p.dst)
    }

    @Test
    fun tcpResetV4IsValid() {
        val syn = tcpSyn(false)
        val rst = Packets.buildTcpReset(Packets.parse(syn, syn.size)!!)!!
        assertEquals(40, rst.size)
        assertEquals(0, Packets.checksum(rst, 0, 20, 0)) // IPv4 header checksum
        assertTransportChecksumValid(rst, v6 = false, proto = Packets.PROTO_TCP)
        val r = Packets.parse(rst, rst.size)!!
        assertArrayEquals(v4Dst, r.src)
        assertArrayEquals(v4Src, r.dst)
        assertEquals(443, r.srcPort)
        assertEquals(51000, r.dstPort)
        assertEquals(Packets.TCP_RST or Packets.TCP_ACK, r.tcpFlags)
        assertEquals(0x01020305L, r.tcpAck) // SYN consumes one sequence number
    }

    @Test
    fun tcpResetV6IsValid() {
        val syn = tcpSyn(true, seq = 0xFFFFFFFFL)
        val rst = Packets.buildTcpReset(Packets.parse(syn, syn.size)!!)!!
        assertEquals(60, rst.size)
        assertTransportChecksumValid(rst, v6 = true, proto = Packets.PROTO_TCP)
        assertEquals(0L, Packets.parse(rst, rst.size)!!.tcpAck) // wraps around
    }

    @Test
    fun noResetForReset() {
        val pkt = tcpSyn(false)
        pkt[20 + 13] = Packets.TCP_RST.toByte()
        assertNull(Packets.buildTcpReset(Packets.parse(pkt, pkt.size)!!))
    }

    @Test
    fun dnsBlockedResponseIsCacheableNxdomainV4AndV6() {
        for (v6 in listOf(false, true)) {
            val q = dnsQuery(v6)
            val p = Packets.parse(q, q.size)!!
            assertTrue(p.isDnsQuery)
            val resp = Packets.buildDnsBlocked(p, q)
            assertNotNull(resp)
            resp!!
            assertTransportChecksumValid(resp, v6, Packets.PROTO_UDP)
            val dns = if (v6) 48 else 28
            assertEquals(0x12, resp[dns].toInt()); assertEquals(0x34, resp[dns + 1].toInt())
            assertEquals(0x81, resp[dns + 2].toInt() and 0xFF) // QR + RD
            assertEquals(0x83, resp[dns + 3].toInt() and 0xFF) // RA + NXDOMAIN
            assertEquals(1, Packets.u16(resp, dns + 4))
            assertEquals(1, Packets.u16(resp, dns + 8)) // one authority record (SOA)
            assertEquals(0, Packets.u16(resp, dns + 10)) // additional records stripped
            assertEquals(12 + 17 + 33, resp.size - dns) // header + question + SOA
            val soa = dns + 12 + 17
            assertEquals(6, Packets.u16(resp, soa + 1)) // TYPE SOA
            assertEquals(Packets.NEGATIVE_TTL.toLong(), Packets.u32(resp, soa + 5)) // TTL
            assertEquals(22, Packets.u16(resp, soa + 9)) // RDLENGTH
            assertEquals(Packets.NEGATIVE_TTL.toLong(), Packets.u32(resp, soa + 29)) // MINIMUM
            val r = Packets.parse(resp, resp.size)!!
            assertEquals(53, r.srcPort)
            assertEquals(40000, r.dstPort)
        }
    }

    @Test
    fun rejectsGarbage() {
        assertNull(Packets.parse(ByteArray(0), 0))
        assertNull(Packets.parse(byteArrayOf(0x45, 0), 2))
        assertNull(Packets.parse(ByteArray(40) { 0x10 }, 40))
    }
}
