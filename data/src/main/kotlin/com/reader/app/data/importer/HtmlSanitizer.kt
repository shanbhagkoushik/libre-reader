package com.reader.app.data.importer

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import java.net.URI

/** Rebuild from known elements. Never serialize arbitrary attributes, namespaces or HTML. */
internal object HtmlSanitizer {
    private val allowed = ("p div span section aside blockquote q cite em strong b i u s del sup sub " +
        "code pre h1 h2 h3 h4 h5 h6 hr br ul ol li dl dt dd table caption thead tbody tfoot tr th td a img").split(' ').toSet()
    private val id = Regex("[A-Za-z][A-Za-z0-9_.-]{0,120}")

    fun clean(html: String, book: ConvertedBook): String {
        val body = Jsoup.parseBodyFragment(html).body()
        body.select("script,iframe,object,embed,form,style,link,svg,math,template,video,audio,base,meta,noscript").remove()
        require(body.getAllElements().size <= 100000) { "Chapter markup is too complex" }
        if (!body.hasText() && body.selectFirst("img") == null) return ""
        val output = StringBuilder()
        fun visit(node: Node, depth: Int) {
            require(depth <= 100) { "Markup nested too deeply" }
            if (node is TextNode) {
                output.append(xml(node.wholeText))
                return
            }
            if (node !is Element) return
            val tag = node.normalName()
            if (tag == "img") {
                val src = node.attr("src")
                val alt = xml(node.attr("alt"))
                if (src in book.images) output.append("""<img src="$src" alt="$alt"/>""") else output.append(alt)
                return
            }
            if (tag in allowed) {
                output.append("<$tag")
                node.id().takeIf(id::matches)?.let { output.append(""" id="$it"""") }
                if (tag == "a") {
                    val href = node.attr("href").trim()
                    if (href.startsWith('#') && id.matches(href.drop(1))) {
                        output.append(""" href="$href"""")
                    } else {
                        val url = runCatching { URI(href) }.getOrNull()
                        if (url?.scheme in setOf("https", "http") && url?.host != null) {
                            output.append(""" href="${xml(href)}"""")
                        }
                    }
                }
                if (tag == "br" || tag == "hr") {
                    output.append("/>")
                    return
                }
                output.append(">")
            }
            node.childNodes().forEach { visit(it, depth + 1) }
            if (tag in allowed) output.append("</$tag>")
        }
        body.childNodes().forEach { visit(it, 0) }
        return output.toString()
    }
}
