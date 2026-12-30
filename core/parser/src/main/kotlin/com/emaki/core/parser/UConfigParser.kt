package com.emaki.core.parser

import org.jsoup.Jsoup
import org.jsoup.nodes.Element

object UConfigParser {
    private const val PAGE_TYPE = "uconfig"

    fun parse(html: String): ParseResult<UConfigPage> {
        if (html.isBlank()) return ParseResult.Failure(PAGE_TYPE, listOf("html"))
        ParserSupport.detectRestrictions(html)?.let { return it }
        val doc = try {
            Jsoup.parse(html)
        } catch (e: Exception) {
            return ParseResult.Failure(PAGE_TYPE, listOf("html"), e.message)
        }
        val sections = ArrayList<UConfigSection>()
        var title: String? = null
        var anchor: String? = null
        var items = ArrayList<UConfigItem>()

        fun flush() {
            val sectionTitle = title ?: return
            sections += UConfigSection(title = sectionTitle, anchor = anchor, items = items.toList())
            items = ArrayList()
        }

        for (element in doc.select("h2, div.optouter")) {
            if (element.tagName() == "h2") {
                flush()
                title = element.text().trim()
                anchor = element.previousElementSibling()
                    ?.takeIf { it.tagName() == "a" && it.hasAttr("name") }
                    ?.attr("name")
                    ?.takeIf { it.isNotEmpty() }
                    ?: element.attr("id").takeIf { it.isNotEmpty() }
            } else if (title != null) {
                val item = parseOptouter(element)
                if (item.fields.isNotEmpty()) items += item
            }
        }
        flush()
        if (sections.isEmpty()) return ParseResult.Failure(PAGE_TYPE, listOf("sections"))
        if (sections.none { it.items.isNotEmpty() }) return ParseResult.Failure(PAGE_TYPE, listOf("fields"))
        return ParseResult.Success(UConfigPage(sections))
    }

    private fun parseOptouter(block: Element): UConfigItem {
        val prompt = block.children().firstOrNull { it.tagName() == "p" }
            ?.text()?.trim()?.takeIf { it.isNotEmpty() }
        val fields = ArrayList<UConfigField>()
        val radioIndex = HashMap<String, Int>()
        for (control in block.select("input, select, textarea")) {
            when (control.tagName()) {
                "select" -> {
                    val name = control.attr("name").trim()
                    if (name.isEmpty()) continue
                    val options = control.select("option").map { option ->
                        UConfigOption(
                            value = if (option.hasAttr("value")) option.attr("value") else option.text().trim(),
                            label = option.text().trim(),
                            selected = option.hasAttr("selected"),
                        )
                    }
                    fields += UConfigField(
                        name = name,
                        type = UConfigFieldType.SELECT,
                        value = options.firstOrNull { it.selected }?.value,
                        options = options,
                    )
                }
                "textarea" -> {
                    val name = control.attr("name").trim()
                    if (name.isEmpty()) continue
                    fields += UConfigField(name = name, type = UConfigFieldType.TEXTAREA, value = control.text())
                }
                "input" -> parseInput(control, block, fields, radioIndex)
            }
        }
        return UConfigItem(prompt = prompt, fields = fields)
    }

    private fun parseInput(
        input: Element,
        block: Element,
        fields: ArrayList<UConfigField>,
        radioIndex: MutableMap<String, Int>,
    ) {
        val type = input.attr("type").lowercase()
        when (type) {
            "radio" -> {
                val name = input.attr("name").trim()
                if (name.isEmpty()) return
                val option = UConfigOption(
                    value = input.attr("value"),
                    label = input.labelText(),
                    selected = input.hasAttr("checked"),
                    disabled = input.hasAttr("disabled"),
                )
                val existing = radioIndex[name]
                if (existing != null) {
                    val field = fields[existing]
                    val options = field.options + option
                    fields[existing] = field.copy(
                        options = options,
                        value = options.firstOrNull { it.selected }?.value ?: field.value,
                    )
                } else {
                    radioIndex[name] = fields.size
                    fields += UConfigField(
                        name = name,
                        type = UConfigFieldType.RADIO,
                        value = option.value.takeIf { option.selected },
                        options = listOf(option),
                    )
                }
            }
            "checkbox" -> {
                val name = input.attr("name").trim()
                if (name.isEmpty()) return
                fields += UConfigField(
                    name = name,
                    type = UConfigFieldType.CHECKBOX,
                    value = input.attr("value"),
                    checked = input.hasAttr("checked"),
                    label = input.labelText().takeIf { it.isNotEmpty() },
                )
            }
            "text" -> {
                val name = input.attr("name").trim()
                if (name.isEmpty()) return
                fields += UConfigField(name = name, type = UConfigFieldType.TEXT, value = input.attr("value"))
            }
            "hidden", "submit", "button", "reset", "file", "image" -> Unit
        }
    }

    private fun Element.labelText(): String {
        val label = closest("label") ?: return ""
        val clone = label.clone()
        clone.select("input, select, textarea, span").remove()
        return clone.text().trim()
    }
}
