package com.xiomiao.box.image

import java.io.OutputStream

class GifWriter(private val out: OutputStream, private val w: Int, private val h: Int, loop: Boolean) {
    init {
        out.write("GIF89a".toByteArray(Charsets.US_ASCII))
        le16(w); le16(h)
        out.write(0x70); out.write(0); out.write(0)
        if (loop) {
            out.write(0x21); out.write(0xFF); out.write(11)
            out.write("NETSCAPE2.0".toByteArray(Charsets.US_ASCII))
            out.write(3); out.write(1); le16(0); out.write(0)
        }
    }

    private fun le16(v: Int) { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }

    fun addFrame(argb: IntArray, delayCs: Int, dither: Boolean = true) {
        val pal = buildPalette(argb)
        val idx = map(argb, pal, dither)

        out.write(0x21); out.write(0xF9); out.write(4)
        out.write(0x04)
        le16(delayCs.coerceIn(2, 65535)); out.write(0); out.write(0)

        out.write(0x2C); le16(0); le16(0); le16(w); le16(h)
        out.write(0x87)
        for (c in pal) { out.write((c shr 16) and 0xFF); out.write((c shr 8) and 0xFF); out.write(c and 0xFF) }
        out.write(8)
        lzw(idx)
        out.write(0)
    }

    fun finish() { out.write(0x3B); out.flush() }

    private fun key(r: Int, g: Int, b: Int) = ((r shr 3) shl 10) or ((g shr 3) shl 5) or (b shr 3)

    private fun buildPalette(px: IntArray): IntArray {
        val hist = IntArray(32768)
        for (p in px) hist[key((p shr 16) and 255, (p shr 8) and 255, p and 255)]++
        var n = 0
        for (c in hist) if (c > 0) n++
        val keys = IntArray(n)
        var j = 0
        for (k in hist.indices) if (hist[k] > 0) keys[j++] = k
        val pal = IntArray(256)
        fun expand(k: Int): Int {
            val r = ((k shr 10) and 31) * 8 + 4; val g = ((k shr 5) and 31) * 8 + 4; val b = (k and 31) * 8 + 4
            return (minOf(r, 255) shl 16) or (minOf(g, 255) shl 8) or minOf(b, 255)
        }
        if (n <= 256) {
            for (i in 0 until n) pal[i] = expand(keys[i])
            return pal
        }

        val starts = ArrayList<Int>(); val ends = ArrayList<Int>(); val counts = ArrayList<Long>()
        fun sum(s: Int, e: Int): Long { var t = 0L; for (i in s until e) t += hist[keys[i]]; return t }
        starts.add(0); ends.add(n); counts.add(sum(0, n))
        while (starts.size < 256) {
            var best = -1; var bc = -1L
            for (i in starts.indices) if (ends[i] - starts[i] > 1 && counts[i] > bc) { bc = counts[i]; best = i }
            if (best < 0) break
            val s = starts[best]; val e = ends[best]
            var rMin = 31; var rMax = 0; var gMin = 31; var gMax = 0; var bMin = 31; var bMax = 0
            for (i in s until e) {
                val k = keys[i]
                val r = (k shr 10) and 31; val g = (k shr 5) and 31; val b = k and 31
                if (r < rMin) rMin = r; if (r > rMax) rMax = r
                if (g < gMin) gMin = g; if (g > gMax) gMax = g
                if (b < bMin) bMin = b; if (b > bMax) bMax = b
            }
            val rs = (rMax - rMin) * 3; val gs = (gMax - gMin) * 4; val bs = (bMax - bMin) * 2
            val axis = if (gs >= rs && gs >= bs) 1 else if (rs >= bs) 0 else 2
            val tmp = LongArray(e - s) { i ->
                val k = keys[s + i]
                val c = when (axis) { 0 -> (k shr 10) and 31; 1 -> (k shr 5) and 31; else -> k and 31 }
                (c.toLong() shl 32) or k.toLong()
            }
            tmp.sort()
            for (i in tmp.indices) keys[s + i] = (tmp[i] and 0xFFFFFFFFL).toInt()
            val half = bc / 2
            var acc = 0L; var cut = s + 1
            for (i in s until e - 1) {
                acc += hist[keys[i]]
                cut = i + 1
                if (acc >= half) break
            }
            starts[best] = s; ends[best] = cut; counts[best] = sum(s, cut)
            starts.add(cut); ends.add(e); counts.add(sum(cut, e))
        }
        for (b in starts.indices) {
            var r = 0L; var g = 0L; var bl = 0L; var t = 0L
            for (i in starts[b] until ends[b]) {
                val k = keys[i]; val c = hist[k].toLong()
                r += ((k shr 10) and 31) * c; g += ((k shr 5) and 31) * c; bl += (k and 31) * c; t += c
            }
            if (t == 0L) continue
            val rr = minOf((r * 8 / t).toInt() + 4, 255); val gg = minOf((g * 8 / t).toInt() + 4, 255); val bb = minOf((bl * 8 / t).toInt() + 4, 255)
            pal[b] = (rr shl 16) or (gg shl 8) or bb
        }
        return pal
    }

    private fun map(px: IntArray, pal: IntArray, dither: Boolean): ByteArray {
        val lut = IntArray(32768) { -1 }
        fun nearest(r: Int, g: Int, b: Int): Int {
            val k = key(r, g, b)
            var v = lut[k]
            if (v >= 0) return v
            var best = 0; var bd = Int.MAX_VALUE
            for (i in pal.indices) {
                val c = pal[i]
                val dr = ((c shr 16) and 255) - r; val dg = ((c shr 8) and 255) - g; val db = (c and 255) - b
                val d = dr * dr * 3 + dg * dg * 4 + db * db * 2
                if (d < bd) { bd = d; best = i }
            }
            lut[k] = best
            return best.also { v = it }
        }
        val res = ByteArray(w * h)
        if (!dither) {
            for (i in px.indices) res[i] = nearest((px[i] shr 16) and 255, (px[i] shr 8) and 255, px[i] and 255).toByte()
            return res
        }
        var cur = IntArray((w + 2) * 3)
        var nxt = IntArray((w + 2) * 3)
        for (y in 0 until h) {
            java.util.Arrays.fill(nxt, 0)
            for (x in 0 until w) {
                val p = px[y * w + x]
                val o = (x + 1) * 3
                val r = (((p shr 16) and 255) + cur[o] / 16).coerceIn(0, 255)
                val g = (((p shr 8) and 255) + cur[o + 1] / 16).coerceIn(0, 255)
                val b = ((p and 255) + cur[o + 2] / 16).coerceIn(0, 255)
                val i = nearest(r, g, b)
                res[y * w + x] = i.toByte()
                val c = pal[i]
                val er = r - ((c shr 16) and 255); val eg = g - ((c shr 8) and 255); val eb = b - (c and 255)
                cur[o + 3] += er * 7; cur[o + 4] += eg * 7; cur[o + 5] += eb * 7
                nxt[o - 3] += er * 3; nxt[o - 2] += eg * 3; nxt[o - 1] += eb * 3
                nxt[o] += er * 5; nxt[o + 1] += eg * 5; nxt[o + 2] += eb * 5
                nxt[o + 3] += er; nxt[o + 4] += eg; nxt[o + 5] += eb
            }
            val t = cur; cur = nxt; nxt = t
        }
        return res
    }

    private val block = ByteArray(255)
    private var blockLen = 0
    private var bitBuf = 0
    private var bitCnt = 0

    private fun putByte(b: Int) {
        block[blockLen++] = b.toByte()
        if (blockLen == 255) flushBlock()
    }

    private fun flushBlock() {
        if (blockLen > 0) { out.write(blockLen); out.write(block, 0, blockLen); blockLen = 0 }
    }

    private fun lzw(data: ByteArray) {
        val clear = 256; val eoi = 257
        val hsize = 5003
        val hkey = IntArray(hsize)
        val hval = IntArray(hsize)
        java.util.Arrays.fill(hkey, -1)
        var nbits = 9
        var maxcode = (1 shl nbits) - 1
        var free = clear + 2
        var clearFlag = false
        bitBuf = 0; bitCnt = 0; blockLen = 0

        fun output(code: Int) {
            bitBuf = bitBuf or (code shl bitCnt)
            bitCnt += nbits
            while (bitCnt >= 8) { putByte(bitBuf and 0xFF); bitBuf = bitBuf ushr 8; bitCnt -= 8 }
            if (free > maxcode || clearFlag) {
                if (clearFlag) { nbits = 9; maxcode = (1 shl nbits) - 1; clearFlag = false }
                else { nbits++; maxcode = if (nbits == 12) 4096 else (1 shl nbits) - 1 }
            }
        }

        output(clear)
        var ent = data[0].toInt() and 0xFF
        for (i in 1 until data.size) {
            val c = data[i].toInt() and 0xFF
            val fcode = (c shl 12) + ent
            var h = ((c shl 4) xor ent) % hsize
            var found = false
            val disp = if (h == 0) 1 else hsize - h
            while (hkey[h] >= 0) {
                if (hkey[h] == fcode) { ent = hval[h]; found = true; break }
                h -= disp
                if (h < 0) h += hsize
            }
            if (found) continue
            output(ent)
            ent = c
            if (free < 4096) {
                hval[h] = free++
                hkey[h] = fcode
            } else {
                java.util.Arrays.fill(hkey, -1)
                free = clear + 2
                clearFlag = true
                output(clear)
            }
        }
        output(ent)
        output(eoi)
        if (bitCnt > 0) { putByte(bitBuf and 0xFF); bitBuf = 0; bitCnt = 0 }
        flushBlock()
    }
}
