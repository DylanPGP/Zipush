package com.zipush.app.jvm

import com.zipush.app.core.*
import org.junit.Assert.*
import org.junit.Test

class HighlightTest {
    private fun toks(text: String, lang: Lang) = Highlighter.highlight(text, lang).map { l -> l.map { it.tok } }
    private fun spans(text: String, lang: Lang) = Highlighter.highlight(text, lang)

    @Test fun languageByExtension() {
        assertEquals(Lang.Markdown, Highlighter.langFor("docs/AUTOFILL.md"))
        assertEquals(Lang.Yaml, Highlighter.langFor(".github/actions/setup-android-build/action.yml"))
        assertEquals(Lang.CLike, Highlighter.langFor("app/Main.kt"))
        assertEquals(Lang.Plain, Highlighter.langFor("LICENSE"))
    }

    @Test fun markdownHeadingListBoldAndFence() {
        val t = toks("# Autofill\n1. **The Android** (x)\n```mermaid\nflowchart TD\n```\nplain `code`", Lang.Markdown)
        assertEquals(listOf(Tok.Heading), t[0])
        assertEquals(listOf(Tok.Keyword, Tok.Bold), t[1])
        assertEquals(listOf(Tok.Meta), t[2]); assertEquals(listOf(Tok.Code), t[3]); assertEquals(listOf(Tok.Meta), t[4])
        assertEquals(listOf(Tok.Code), t[5])
    }

    @Test fun yamlKeysStringsExpressionsAndComments() {
        val y = "name: 'Setup Android Build' # c\n  uses: actions/setup-java@v4\n    java-version: \${{ inputs.java-version }}\n  - name: Setup\n"
        val s = spans(y, Lang.Yaml)
        assertEquals(Tok.Key, s[0][0].tok); assertEquals(Tok.Str, s[0][1].tok); assertEquals(Tok.Comment, s[0].last().tok)
        assertEquals(Tok.Key, s[1][0].tok)
        assertTrue(s[2].any { it.tok == Tok.Meta })
        assertTrue(s[3].any { it.tok == Tok.Key })
    }

    @Test fun codeBlockCommentSpansLines() {
        val t = toks("val a = 1 /* x\nstill\n*/ val b = \"s\" // end", Lang.CLike)
        assertTrue(Tok.Comment in t[0]); assertEquals(listOf(Tok.Comment), t[1]); assertEquals(Tok.Comment, t[2].first())
        assertTrue(Tok.Str in t[2]); assertEquals(Tok.Comment, t[2].last())
    }

    @Test fun spansAreSortedAndInBounds() {
        val src = "fun main() { println(\"hi\\\"x\") // c\n}\n@Test class A { val n = 0x1F }\n\u0000weird\n  - x: [1, 2]\n<a b='c'><!-- x"
        for (lang in Lang.values()) {
            val lines = src.split('\n')
            val res = Highlighter.highlight(src, lang)
            assertEquals(lines.size, res.size)
            res.forEachIndexed { i, ss ->
                var prev = 0
                for (s in ss) { assertTrue("$lang line $i: ${s.start}-${s.end}", s.start >= prev && s.end <= lines[i].length && s.end > s.start); prev = s.end }
            }
        }
    }

    @Test fun jsonAndXml() {
        assertEquals(listOf(Tok.Key, Tok.Str), toks("\"a\": \"b\"", Lang.Json)[0])
        val x = toks("<a href=\"u\">t</a>", Lang.Xml)[0]
        assertTrue(Tok.Key in x && Tok.Str in x)
    }
}

class CodeSearchTest {
    @Test fun findsCaseInsensitiveAcrossLines() {
        val m = CodeSearch.find(listOf("Foo foo", "bar", "FOO"), "foo")
        assertEquals(3, m.size)
        assertEquals(listOf(0, 0, 2), m.map { it.line })
        assertEquals(4, m[1].start)
        assertTrue(CodeSearch.find(listOf("x"), "").isEmpty())
    }
}
