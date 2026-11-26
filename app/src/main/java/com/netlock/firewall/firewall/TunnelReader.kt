package com.netlock.firewall.firewall

import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import java.io.FileDescriptor
import java.io.InterruptedIOException

/**
 * Drains the tunnel of one VPN interface. Every packet that reaches this tunnel belongs to a
 * blocked app and is dropped: nothing is ever forwarded to the internet.
 *
 * The thread sleeps in poll(2) and uses no CPU while blocked apps are idle. A self-pipe wakes
 * it for shutdown. Optional fast-reject answers TCP connection attempts with RST and DNS queries
 * with a cacheable NXDOMAIN so blocked apps give up immediately instead of retrying for minutes.
 */
class TunnelReader(
    private val tun: ParcelFileDescriptor,
    private val rejectFast: () -> Boolean,
    private val onBlocked: (PacketInfo) -> Unit,
) {
    private val wakeRead: FileDescriptor
    private val wakeWrite: FileDescriptor

    @Volatile
    private var running = true
    private val thread: Thread

    init {
        val pipe = Os.pipe()
        wakeRead = pipe[0]
        wakeWrite = pipe[1]
        thread = Thread(::loop, "netlock-tun").apply {
            isDaemon = true
            priority = Thread.NORM_PRIORITY - 1
        }
    }

    fun start(): TunnelReader = apply { thread.start() }

    private fun loop() {
        val fd = tun.fileDescriptor
        val buf = ByteArray(MAX_PACKET)
        val tunPoll = StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }
        val wakePoll = StructPollfd().apply { this.fd = wakeRead; events = OsConstants.POLLIN.toShort() }
        val fds = arrayOf(tunPoll, wakePoll)
        while (running) {
            try {
                tunPoll.revents = 0
                wakePoll.revents = 0
                Os.poll(fds, -1)
                if (!running || wakePoll.revents.toInt() != 0) break
                if (tunPoll.revents.toInt() and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL) != 0) break
                // Drain everything that is queued.
                while (running) {
                    val n = try {
                        Os.read(fd, buf, 0, buf.size)
                    } catch (e: ErrnoException) {
                        if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) break else throw e
                    }
                    if (n <= 0) break
                    handle(fd, buf, n)
                }
            } catch (e: ErrnoException) {
                if (e.errno == OsConstants.EINTR) continue
                if (running) Log.w(TAG, "tunnel read stopped: ${e.message}")
                break
            } catch (e: InterruptedIOException) {
                break
            }
        }
    }

    private fun handle(fd: FileDescriptor, buf: ByteArray, n: Int) {
        val p = Packets.parse(buf, n) ?: return
        runCatching { onBlocked(p) }
        if (!rejectFast()) return
        val reply = when {
            p.isTcp -> Packets.buildTcpReset(p)
            p.isDnsQuery -> Packets.buildDnsBlocked(p, buf)
            else -> null
        } ?: return
        try {
            Os.write(fd, reply, 0, reply.size)
        } catch (_: ErrnoException) {
            // Tunnel full or closing: the packet is still dropped, which is the safe outcome.
        }
    }

    /** Stops the thread and closes the tunnel file descriptor. */
    fun close() {
        running = false
        runCatching { Os.write(wakeWrite, byteArrayOf(1), 0, 1) }
        runCatching { thread.join(500) }
        runCatching { tun.close() }
        runCatching { Os.close(wakeRead) }
        runCatching { Os.close(wakeWrite) }
    }

    private companion object {
        const val TAG = "NetlockTun"
        const val MAX_PACKET = 32767
    }
}
