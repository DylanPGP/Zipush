package com.zipush.app.core

enum class Tok { Plain, Comment, Str, Number, Keyword, Type, Heading, Bold, Code, Key, Punct, Link, Meta }

class Span(val start: Int, val end: Int, val tok: Tok)

enum class Lang { Plain, Markdown, Yaml, Json, Xml, CLike, Hash, Properties }

object Highlighter {
    private val clikeExt = setOf(
        "kt", "kts", "java", "js", "mjs", "ts", "tsx", "jsx", "c", "h", "cpp", "hpp", "cc", "cs", "go", "rs", "swift",
        "dart", "scala", "gradle", "php", "css", "scss", "proto", "groovy"
    )
    private val hashExt = setOf("py", "sh", "bash", "zsh", "rb", "pl", "r", "dockerfile", "mk", "cmake", "toml", "ini", "conf", "env", "gitignore")

    fun langFor(fileName: String): Lang {
        val name = fileName.substringAfterLast('/').lowercase()
        val ext = name.substringAfterLast('.', "")
        return when {
            ext in setOf("md", "markdown", "mdx") -> Lang.Markdown
            ext in setOf("yml", "yaml") -> Lang.Yaml
            ext in setOf("json", "jsonc", "json5") -> Lang.Json
            ext in setOf("xml", "html", "htm", "svg", "plist", "xhtml") -> Lang.Xml
            ext == "properties" -> Lang.Properties
            ext in clikeExt -> Lang.CLike
            ext in hashExt || name in setOf("dockerfile", "makefile", ".gitignore", ".env") -> Lang.Hash
            else -> Lang.Plain
        }
    }

    private val keywords = setOf(
        "abstract", "as", "async", "await", "break", "case", "catch", "class", "const", "continue", "data", "def", "default",
        "do", "else", "enum", "export", "extends", "false", "final", "finally", "for", "fun", "func", "function", "if",
        "implements", "import", "in", "interface", "is", "lambda", "let", "new", "null", "nil", "object", "override", "package",
        "private", "protected", "public", "return", "sealed", "static", "struct", "super", "switch", "this", "throw", "throws",
        "true", "try", "typealias", "val", "var", "void", "when", "while", "with", "yield", "from", "pass", "None", "True",
        "False", "elif", "except", "fi", "then", "esac", "echo", "export", "local", "select", "where", "mod", "use", "pub",
        "impl", "trait", "mut", "ref", "crate", "suspend", "inline", "internal", "open", "companion", "init", "lateinit",
        "by", "using", "namespace", "int", "long", "float", "double", "boolean", "string", "char", "byte"
    )

    fun highlight(text: String, lang: Lang): List<List<Span>> {
        val lines = text.split('\n')
        val out = ArrayList<List<Span>>(lines.size)
        var inBlock = false
        var fence = false
        var blockEnd = "*/"
        for (raw in lines) {
            val line = raw.trimEnd('\r')
            val spans = ArrayList<Span>()
            when (lang) {
                Lang.Markdown -> {
                    val t = line.trimStart()
                    if (t.startsWith("```") || t.startsWith("~~~")) {
                        spans += Span(0, line.length, Tok.Meta); fence = !fence
                    } else if (fence) {
                        spans += Span(0, line.length, Tok.Code)
                    } else markdownLine(line, spans)
                }
                Lang.Yaml -> yamlLine(line, spans)
                Lang.Json -> jsonLine(line, spans)
                Lang.Xml -> {
                    inBlock = xmlLine(line, spans, inBlock)
                }
                Lang.Properties -> propsLine(line, spans)
                Lang.CLike, Lang.Hash -> {
                    val r = codeLine(line, spans, lang == Lang.CLike, inBlock, blockEnd)
                    inBlock = r.first; blockEnd = r.second
                }
                Lang.Plain -> {}
            }
            out += spans
        }
        return out
    }

    private fun isIdStart(c: Char) = c.isLetter() || c == '_' || c == '$'
    private fun isId(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    private fun codeLine(line: String, out: MutableList<Span>, clike: Boolean, startInBlock: Boolean, startEnd: String): Pair<Boolean, String> {
        var i = 0
        var inBlock = startInBlock
        var end = startEnd
        val n = line.length
        if (inBlock) {
            val e = line.indexOf(end)
            if (e < 0) { if (n > 0) out += Span(0, n, Tok.Comment); return true to end }
            out += Span(0, e + end.length, Tok.Comment); i = e + end.length; inBlock = false
        }
        while (i < n) {
            val c = line[i]
            when {
                clike && line.startsWith("//", i) || !clike && c == '#' -> { out += Span(i, n, Tok.Comment); return false to end }
                clike && line.startsWith("/*", i) -> {
                    val e = line.indexOf("*/", i + 2)
                    if (e < 0) { out += Span(i, n, Tok.Comment); return true to "*/" }
                    out += Span(i, e + 2, Tok.Comment); i = e + 2
                }
                c == '"' || c == '\'' || c == '`' -> {
                    if (line.startsWith("\"\"\"", i)) {
                        val e = line.indexOf("\"\"\"", i + 3)
                        if (e < 0) { out += Span(i, n, Tok.Str); return true to "\"\"\"" }
                        out += Span(i, e + 3, Tok.Str); i = e + 3
                    } else {
                        var j = i + 1
                        while (j < n && line[j] != c) { if (line[j] == '\\') j++; j++ }
                        val stop = minOf(j + 1, n)
                        out += Span(i, stop, Tok.Str); i = stop
                    }
                }
                c.isDigit() -> {
                    var j = i + 1
                    while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '_')) j++
                    out += Span(i, j, Tok.Number); i = j
                }
                c == '@' && i + 1 < n && isIdStart(line[i + 1]) -> {
                    var j = i + 1; while (j < n && isId(line[j])) j++
                    out += Span(i, j, Tok.Meta); i = j
                }
                isIdStart(c) -> {
                    var j = i + 1; while (j < n && isId(line[j])) j++
                    val w = line.substring(i, j)
                    when {
                        w in keywords -> out += Span(i, j, Tok.Keyword)
                        w[0].isUpperCase() && w.length > 1 -> out += Span(i, j, Tok.Type)
                    }
                    i = j
                }
                else -> i++
            }
        }
        return inBlock to end
    }

    private fun markdownLine(line: String, out: MutableList<Span>) {
        val t = line.trimStart()
        val lead = line.length - t.length
        if (t.startsWith("#")) {
            val hashes = t.takeWhile { it == '#' }.length
            if (hashes in 1..6 && (t.length == hashes || t[hashes] == ' ')) { out += Span(lead, line.length, Tok.Heading); return }
        }
        if (t.startsWith(">")) { out += Span(lead, line.length, Tok.Comment); return }
        var i = 0
        val m = Regex("^(\\s*)([-*+]|\\d+[.)])\\s").find(line)
        if (m != null) { out += Span(m.groups[2]!!.range.first, m.groups[2]!!.range.last + 1, Tok.Keyword); i = m.range.last + 1 }
        val n = line.length
        while (i < n) {
            when {
                line.startsWith("**", i) -> {
                    val e = line.indexOf("**", i + 2)
                    if (e > i + 2) { out += Span(i, e + 2, Tok.Bold); i = e + 2 } else i += 2
                }
                line[i] == '`' -> {
                    val e = line.indexOf('`', i + 1)
                    if (e > i) { out += Span(i, e + 1, Tok.Code); i = e + 1 } else i++
                }
                line[i] == '[' -> {
                    val close = line.indexOf("](", i)
                    val end = if (close > i) line.indexOf(')', close) else -1
                    if (end > close) { out += Span(i, end + 1, Tok.Link); i = end + 1 } else i++
                }
                else -> i++
            }
        }
    }

    private fun yamlLine(line: String, out: MutableList<Span>) {
        val n = line.length
        val hash = findComment(line)
        val body = if (hash >= 0) hash else n
        val m = Regex("^(\\s*(?:-\\s+)*)(\"[^\"]*\"|'[^']*'|[A-Za-z0-9_.\\-/ ]+?)(\\s*:)(\\s|$)").find(line.substring(0, body))
        var valueStart = 0
        if (m != null) {
            val k = m.groups[2]!!
            out += Span(k.range.first, k.range.last + 1, Tok.Key)
            valueStart = m.groups[3]!!.range.last + 1
        } else {
            val dash = Regex("^\\s*-\\s+").find(line.substring(0, body))
            if (dash != null) { val d = dash.value.indexOf('-'); out += Span(d, d + 1, Tok.Punct); valueStart = dash.range.last + 1 }
        }
        scalar(line, valueStart, body, out)
        if (hash >= 0) out += Span(hash, n, Tok.Comment)
    }

    private fun findComment(line: String): Int {
        var q = 0.toChar()
        for (i in line.indices) {
            val c = line[i]
            if (q != 0.toChar()) { if (c == q) q = 0.toChar() }
            else if (c == '"' || c == '\'') q = c
            else if (c == '#' && (i == 0 || line[i - 1] == ' ' || line[i - 1] == '\t')) return i
        }
        return -1
    }

    private fun scalar(line: String, from: Int, to: Int, out: MutableList<Span>) {
        var i = from
        while (i < to) {
            val c = line[i]
            when {
                line.startsWith("\${{", i) -> {
                    val e = line.indexOf("}}", i)
                    val stop = if (e < 0) to else minOf(e + 2, to)
                    out += Span(i, stop, Tok.Meta); i = stop
                }
                c == '"' || c == '\'' -> {
                    var j = i + 1
                    while (j < to && line[j] != c) { if (c == '"' && line[j] == '\\') j++; j++ }
                    val stop = minOf(j + 1, to); out += Span(i, stop, Tok.Str); i = stop
                }
                c.isDigit() && (i == 0 || !isId(line[i - 1])) -> {
                    var j = i + 1; while (j < to && (line[j].isLetterOrDigit() || line[j] == '.')) j++
                    out += Span(i, j, Tok.Number); i = j
                }
                isIdStart(c) -> {
                    var j = i + 1; while (j < to && (isId(line[j]) || line[j] == '-')) j++
                    if (line.substring(i, j) in setOf("true", "false", "null", "yes", "no", "on", "off")) out += Span(i, j, Tok.Keyword)
                    i = j
                }
                else -> i++
            }
        }
    }

    private fun jsonLine(line: String, out: MutableList<Span>) {
        val n = line.length
        var i = 0
        while (i < n) {
            val c = line[i]
            when {
                c == '"' -> {
                    var j = i + 1
                    while (j < n && line[j] != '"') { if (line[j] == '\\') j++; j++ }
                    val stop = minOf(j + 1, n)
                    var k = stop; while (k < n && line[k] == ' ') k++
                    out += Span(i, stop, if (k < n && line[k] == ':') Tok.Key else Tok.Str); i = stop
                }
                c.isDigit() || (c == '-' && i + 1 < n && line[i + 1].isDigit()) -> {
                    var j = i + 1; while (j < n && (line[j].isLetterOrDigit() || line[j] == '.' || line[j] == '-' || line[j] == '+')) j++
                    out += Span(i, j, Tok.Number); i = j
                }
                c.isLetter() -> {
                    var j = i + 1; while (j < n && line[j].isLetter()) j++
                    if (line.substring(i, j) in setOf("true", "false", "null")) out += Span(i, j, Tok.Keyword)
                    i = j
                }
                else -> i++
            }
        }
    }

    private fun propsLine(line: String, out: MutableList<Span>) {
        val t = line.trimStart()
        if (t.startsWith("#") || t.startsWith("!")) { out += Span(line.length - t.length, line.length, Tok.Comment); return }
        val eq = line.indexOfFirst { it == '=' || it == ':' }
        if (eq > 0) { out += Span(0, eq, Tok.Key); if (eq + 1 < line.length) out += Span(eq + 1, line.length, Tok.Str) }
    }

    private fun xmlLine(line: String, out: MutableList<Span>, startInComment: Boolean): Boolean {
        val n = line.length
        var i = 0
        if (startInComment) {
            val e = line.indexOf("-->")
            if (e < 0) { if (n > 0) out += Span(0, n, Tok.Comment); return true }
            out += Span(0, e + 3, Tok.Comment); i = e + 3
        }
        while (i < n) {
            if (line.startsWith("<!--", i)) {
                val e = line.indexOf("-->", i + 4)
                if (e < 0) { out += Span(i, n, Tok.Comment); return true }
                out += Span(i, e + 3, Tok.Comment); i = e + 3
            } else if (line[i] == '<') {
                var j = i + 1
                while (j < n && line[j] != '>' && line[j] != ' ' && line[j] != '\t') j++
                out += Span(i, j, Tok.Keyword)
                while (j < n && line[j] != '>') {
                    if (line[j] == '"' || line[j] == '\'') {
                        val q = line[j]; var k = j + 1
                        while (k < n && line[k] != q) k++
                        val stop = minOf(k + 1, n); out += Span(j, stop, Tok.Str); j = stop
                    } else if (isIdStart(line[j])) {
                        var k = j + 1; while (k < n && (isId(line[k]) || line[k] == ':' || line[k] == '-')) k++
                        out += Span(j, k, Tok.Key); j = k
                    } else j++
                }
                if (j < n) { out += Span(j, j + 1, Tok.Keyword); j++ }
                i = j
            } else i++
        }
        return false
    }
}

class Match(val line: Int, val start: Int, val end: Int)

object CodeSearch {
    fun find(lines: List<String>, query: String, cap: Int = 3000): List<Match> {
        if (query.isEmpty()) return emptyList()
        val out = ArrayList<Match>()
        for ((i, l) in lines.withIndex()) {
            var from = 0
            while (out.size < cap) {
                val at = l.indexOf(query, from, ignoreCase = true)
                if (at < 0) break
                out += Match(i, at, at + query.length)
                from = at + query.length
            }
            if (out.size >= cap) break
        }
        return out
    }
}
