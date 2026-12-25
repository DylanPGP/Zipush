package com.zipush.app.core

object NaturalOrder : Comparator<String> {
    override fun compare(a: String, b: String): Int {
        val x = a.split('/')
        val y = b.split('/')
        for (i in 0 until minOf(x.size, y.size)) segment(x[i], y[i]).let { if (it != 0) return it }
        return x.size - y.size
    }

    private fun segment(a: String, b: String): Int {
        var i = 0
        var j = 0
        while (i < a.length && j < b.length) {
            if (digit(a[i]) && digit(b[j])) {
                val m = a.substring(i).takeWhile(::digit)
                val n = b.substring(j).takeWhile(::digit)
                val p = m.trimStart('0')
                val q = n.trimStart('0')
                val c = if (p.length != q.length) p.length - q.length else p.compareTo(q)
                if (c != 0) return c
                i += m.length; j += n.length
            } else {
                val c = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                if (c != 0) return c
                i++; j++
            }
        }
        val rest = (a.length - i) - (b.length - j)
        return if (rest != 0) rest else a.compareTo(b)
    }

    private fun digit(c: Char) = c in '0'..'9'
}
