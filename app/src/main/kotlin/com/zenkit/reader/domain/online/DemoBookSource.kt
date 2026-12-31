package com.zenkit.reader.domain.online

/**
 * 内置示例书源：仅作规则演示（Project Gutenberg 公版书籍站点），不内置任何盗版或破解源；
 * 站点改版可能导致规则失效，用户可自行编辑、删除或导入自己的书源。
 */
object DemoBookSource {
    const val SOURCE_KEY = "gutenberg-demo"

    val JSON: String = """
        {
          "format": "zenkit-reader-source",
          "version": 1,
          "id": "gutenberg-demo",
          "name": "古腾堡计划（示例书源）",
          "description": "仅作规则演示：Project Gutenberg 公版书籍站点，站点改版可能导致规则失效；内容由用户自行访问，请遵守当地法律与站点条款。",
          "baseUrl": "https://www.gutenberg.org",
          "charset": "UTF-8",
          "headers": {
            "Accept-Language": "en-US,en;q=0.9"
          },
          "search": {
            "url": "/ebooks/search/?query={{key}}",
            "list": "li.booklink",
            "title": "span.title",
            "author": "span.subtitle",
            "link": "a@href",
            "cover": ""
          },
          "detail": {
            "url": "{{bookUrl}}",
            "title": "h1.title",
            "author": "table.bibrec tr:has(th:contains(Author)) td a",
            "cover": "img.cover@src"
          },
          "chapters": {
            "url": "{{bookUrl}}",
            "list": "table#downloads a[href$=\".html\"]",
            "title": "",
            "link": "a@href"
          },
          "content": {
            "url": "{{chapterUrl}}",
            "selector": "body",
            "paragraph": "p",
            "remove": ["#pg-header", "#pg-footer", ".pg-boilerplate", "table"],
            "replacements": [
              {"pattern": "\\[Illustration[^\\]]*\\]", "replacement": ""}
            ]
          }
        }
    """.trimIndent()
}
