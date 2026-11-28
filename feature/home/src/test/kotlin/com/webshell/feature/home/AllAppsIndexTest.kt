package com.webshell.feature.home

import com.webshell.core.data.WebAppEntity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AllAppsIndexTest {

    private val testReadings = mapOf(
        '百' to "bai",
        '度' to "du",
        '知' to "zhi",
        '乎' to "hu",
        '微' to "wei",
        '博' to "bo",
        '支' to "zhi",
        '付' to "fu",
        '宝' to "bao",
        '中' to "zhong",
        '国' to "guo",
    )

    @Before
    fun setUp() {
        AllAppsIndex.pinyinResolver = AllAppsIndex.PinyinResolver { c -> testReadings[c] }
    }

    @After
    fun tearDown() {
        AllAppsIndex.pinyinResolver = AllAppsIndex.defaultPinyinResolver
    }

    private fun app(
        title: String,
        createdAt: Long = 0L,
    ) = WebAppEntity(
        id = title,
        title = title,
        url = "https://example.com/$title",
        iconUrl = null,
        desktopMode = false,
        darkMode = false,
        keepAlive = false,
        isFavorite = false,
        homePage = 0,
        homeCellIndex = 0,
        folderId = null,
        createdAt = createdAt,
    )

    @Test
    fun `ascii titles group by uppercase first letter`() {
        assertEquals("A", AllAppsIndex.sectionKey("apple"))
        assertEquals("B", AllAppsIndex.sectionKey("Banana"))
        assertEquals("G", AllAppsIndex.sectionKey("GitHub"))
    }

    @Test
    fun `chinese titles group by pinyin first letter`() {
        assertEquals("B", AllAppsIndex.sectionKey("百度"))
        assertEquals("Z", AllAppsIndex.sectionKey("知乎"))
        assertEquals("W", AllAppsIndex.sectionKey("微博"))
    }

    @Test
    fun `digits and symbols fall into other section`() {
        assertEquals("#", AllAppsIndex.sectionKey("123导航"))
        assertEquals("#", AllAppsIndex.sectionKey("!bang"))
        assertEquals("#", AllAppsIndex.sectionKey(""))
        assertEquals("#", AllAppsIndex.sectionKey("  "))
    }

    @Test
    fun `sections sort A to Z with other last`() {
        val sections = AllAppsIndex.buildSections(
            listOf(app("知乎"), app("123"), app("百度"), app("Apple")),
        )
        assertEquals(listOf("A", "B", "Z", "#"), sections.map { it.letter })
    }

    @Test
    fun `apps within a section sort by pinyin-aware title order`() {
        // 同为 Z 区：支付宝(zhifubao) 应排在 中国(zhongguo) 之前（拼音序而非码位序）
        val sections = AllAppsIndex.buildSections(
            listOf(app("中国"), app("支付宝"), app("知乎")),
        )
        assertEquals(listOf("Z"), sections.map { it.letter })
        assertEquals(
            listOf("支付宝", "知乎", "中国"),
            sections.single().apps.map { it.title },
        )
    }

    @Test
    fun `flatten interleaves headers and records section first indices`() {
        val sections = AllAppsIndex.buildSections(
            listOf(app("Banana"), app("Apple"), app("123")),
        )
        val flat = AllAppsIndex.flatten(sections)
        assertEquals(
            listOf("H:A", "Apple", "H:B", "Banana", "H:#", "123"),
            flat.items.map {
                when (it) {
                    is AllAppsIndex.Item.Header -> "H:${it.letter}"
                    is AllAppsIndex.Item.Entry -> it.app.title
                }
            },
        )
        assertEquals(mapOf("A" to 0, "B" to 2, "#" to 4), flat.sectionFirstIndex)
    }

    @Test
    fun `search matches titles and urls without changing alphabetical order`() {
        val sections = AllAppsIndex.buildSections(
            listOf(app("知乎"), app("GitHub"), app("Gmail").copy(url = "https://github.example.com")),
        )
        val filtered = AllAppsIndex.filterSections(sections, "  GITHUB  ")
        assertEquals(listOf("G"), filtered.map { it.letter })
        assertEquals(listOf("GitHub", "Gmail"), filtered.single().apps.map { it.title })
        assertEquals(listOf("知乎"), AllAppsIndex.filterSections(sections, "知").single().apps.map { it.title })
    }

    @Test
    fun `blank search reuses the existing index and missing search drops empty sections`() {
        val sections = AllAppsIndex.buildSections(listOf(app("Apple"), app("百度")))
        assertEquals(sections, AllAppsIndex.filterSections(sections, "  "))
        assertEquals(emptyList<AllAppsIndex.Section>(), AllAppsIndex.filterSections(sections, "missing"))
        assertEquals(
            mapOf("B" to 0),
            AllAppsIndex.flatten(AllAppsIndex.filterSections(sections, "百度")).sectionFirstIndex,
        )
    }

    @Test
    fun `flattenByTime sorts newest first without headers`() {
        val sections = AllAppsIndex.buildSections(
            listOf(
                app("Apple", createdAt = 10),
                app("知乎", createdAt = 30),
                app("Banana", createdAt = 20),
                app("Avocado", createdAt = 30),
            ),
        )
        val flat = AllAppsIndex.flattenByTime(sections)
        // 新建在前；同时刻（30）按标题稳定排序
        assertEquals(
            listOf("Avocado", "知乎", "Banana", "Apple"),
            flat.items.map { (it as AllAppsIndex.Item.Entry).app.title },
        )
        assertTrue(flat.items.all { it is AllAppsIndex.Item.Entry })
        assertEquals(emptyMap<String, Int>(), flat.sectionFirstIndex)
    }

    @Test
    fun `flattenByTime composes with search filtering`() {
        val sections = AllAppsIndex.buildSections(
            listOf(app("Apple", createdAt = 1), app("Banana", createdAt = 2)),
        )
        val flat = AllAppsIndex.flattenByTime(AllAppsIndex.filterSections(sections, "ban"))
        assertEquals(
            listOf("Banana"),
            flat.items.map { (it as AllAppsIndex.Item.Entry).app.title },
        )
    }

    @Test
    fun `han character gate and transliteration normalization handle edge inputs`() {
        assertTrue(AllAppsIndex.isHanCharacter('中'))
        assertFalse(AllAppsIndex.isHanCharacter('A'))
        assertFalse(AllAppsIndex.isHanCharacter('1'))
        assertFalse(AllAppsIndex.isHanCharacter('あ'))
        assertEquals("zhong", AllAppsIndex.normalizeTransliterated("zhōng"))
        assertEquals("lu", AllAppsIndex.normalizeTransliterated("lǜ "))
        assertNull(AllAppsIndex.normalizeTransliterated("123!"))
        assertNull(AllAppsIndex.normalizeTransliterated(""))
    }
}
