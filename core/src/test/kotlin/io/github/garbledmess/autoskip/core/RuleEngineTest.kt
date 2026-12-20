package io.github.garbledmess.autoskip.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RuleEngineTest {

    private val shippedRules: RuleSet by lazy {
        // Gradle runs tests with the module directory as the working directory.
        RuleSet.parse(File("../rules/rules.json").readText())
    }
    private val engine by lazy { RuleEngine(shippedRules) }
    private val all = SkipType.entries.toSet()
    private val en = listOf("en")

    private fun node(
        text: String? = null,
        desc: String? = null,
        id: String? = null,
        clickable: Boolean = false,
        visible: Boolean = true,
        enabled: Boolean = true,
        vararg kids: JsonUiNode,
    ) = JsonUiNode(
        viewId = id, text = text, contentDescription = desc, isClickable = clickable,
        isVisible = visible, isEnabled = enabled, children = kids.toList(),
    )

    private fun tree(vararg kids: JsonUiNode) = node(kids = kids).also { it.linkParents(null) }

    @Test
    fun `shipped rules file parses and covers every skip type`() {
        val types = engine.rulesFor("com.example.any").keys
        assertEquals(SkipType.entries.toSet(), types)
    }

    @Test
    fun `clicks a clickable button labelled Skip Intro`() {
        val root = tree(node(text = "Skip Intro", clickable = true))
        val m = engine.find("com.example.app", root, en, all).single()
        assertEquals(SkipType.INTRO, m.type)
        assertEquals(Match.MatchedBy.TEXT, m.matchedBy)
        assertTrue(m.target.isClickable)
    }

    @Test
    fun `matching ignores case and extra whitespace and curly apostrophes`() {
        val root = tree(node(text = "  skip   RECAP ", clickable = true), node(text = "I\u2019m still watching", clickable = true))
        val types = engine.find("com.example.app", root, en, all).map { it.type }
        assertEquals(listOf(SkipType.RECAP, SkipType.STILL_WATCHING), types)
    }

    @Test
    fun `walks up to the clickable parent of a plain label`() {
        val label = node(text = "Skip Credits")
        val button = node(clickable = true, kids = arrayOf(label))
        val root = tree(button)
        val m = engine.find("com.example.app", root, en, all).single()
        assertEquals(SkipType.CREDITS, m.type)
        assertTrue(m.target === button)
        assertTrue(m.matched === label)
    }

    @Test
    fun `matches content description when there is no text`() {
        val root = tree(node(desc = "Skip Ad", clickable = true))
        val m = engine.find("com.example.app", root, en, all).single()
        assertEquals(SkipType.AD, m.type)
        assertEquals(Match.MatchedBy.CONTENT_DESCRIPTION, m.matchedBy)
    }

    @Test
    fun `ignores invisible and disabled buttons`() {
        val root = tree(
            node(text = "Skip Intro", clickable = true, visible = false),
            node(text = "Next Episode", clickable = true, enabled = false),
        )
        assertTrue(engine.find("com.example.app", root, en, all).isEmpty())
    }

    @Test
    fun `respects which skip types are turned on`() {
        val root = tree(node(text = "Skip Intro", clickable = true), node(text = "Next Episode", clickable = true))
        val m = engine.find("com.example.app", root, en, setOf(SkipType.NEXT_EPISODE))
        assertEquals(listOf(SkipType.NEXT_EPISODE), m.map { it.type })
    }

    @Test
    fun `still watching needs a real button, so a row title is left alone`() {
        val root = tree(node(text = "Continue Watching"))
        assertTrue(engine.find("com.example.app", root, en, all).isEmpty())
    }

    @Test
    fun `plain Skip only counts as an ad skip in YouTube`() {
        val root = tree(node(text = "Skip", clickable = true))
        assertTrue(engine.find("com.example.app", root, en, all).isEmpty())
        val yt = engine.find("com.amazon.firetv.youtube", root, en, all).single()
        assertEquals(SkipType.AD, yt.type)
    }

    @Test
    fun `uses the device language and falls back to English`() {
        val root = tree(node(text = "Intro überspringen", clickable = true), node(text = "Skip Recap", clickable = true))
        val types = engine.find("com.example.app", root, listOf("de", "en"), all).map { it.type }
        assertEquals(listOf(SkipType.INTRO, SkipType.RECAP), types)
    }

    @Test
    fun `view id rules match full and short ids`() {
        val rules = RuleSet(
            version = 1,
            apps = mapOf(
                "com.example.app" to AppRules(
                    inheritDefaults = false,
                    skips = mapOf("intro" to SkipRule(viewIds = listOf("skip_intro_button"))),
                ),
            ),
        )
        val root = tree(node(id = "com.example.app:id/skip_intro_button", desc = "Skip", clickable = true))
        val m = RuleEngine(rules).find("com.example.app", root, en, all).single()
        assertEquals(Match.MatchedBy.VIEW_ID, m.matchedBy)
    }

    @Test
    fun `exclusions win over matches`() {
        val rules = RuleSet(
            version = 1,
            defaults = mapOf("intro" to SkipRule(text = mapOf("en" to listOf("Skip Intro")), exclude = listOf("Skip Intro"))),
        )
        val root = tree(node(text = "Skip Intro", clickable = true))
        assertTrue(RuleEngine(rules).find("com.example.app", root, en, all).isEmpty())
    }

    @Test
    fun `user-added labels are matched`() {
        val root = tree(node(text = "Passer", clickable = true))
        val m = engine.find("com.example.app", root, en, all, mapOf(SkipType.INTRO to listOf("passer")))
        assertEquals(SkipType.INTRO, m.single().type)
    }

    @Test
    fun `never acts in ignored packages such as the launcher`() {
        val root = tree(node(text = "Skip Intro", clickable = true), node(text = "Ad"))
        assertTrue(engine.find("com.amazon.tv.launcher", root, en, all).isEmpty())
        assertFalse(engine.isAdShowing("com.amazon.tv.launcher", root))
    }

    @Test
    fun `detects unskippable ad markers`() {
        assertTrue(engine.isAdShowing("com.example.app", tree(node(text = "Ad 1 of 3 · 0:25"))))
        assertTrue(engine.isAdShowing("com.example.app", tree(node(text = "Advert"))))
        assertFalse(engine.isAdShowing("com.example.app", tree(node(text = "Adventure Time"))))
        assertFalse(engine.isAdShowing("com.example.app", tree(node(text = "Add to My List"))))
    }

    @Test
    fun `synthetic capture fixture round-trips and matches`() {
        val text = javaClass.getResource("/fixtures/synthetic_player.json")!!.readText()
        val capture = Capture.parse(text)
        val matches = engine.find(capture.packageName, capture.root, en, all)
        assertEquals(listOf(SkipType.INTRO), matches.map { it.type })
        assertEquals("com.example.player:id/skip_container", matches.single().target.viewId)
        assertTrue(engine.isAdShowing(capture.packageName, capture.root))
        assertTrue(engine.looksInteresting(capture.root))
        val again = Capture.parse(Capture.encode(capture))
        assertEquals(capture.root.children.size, again.root.children.size)
    }

    @Test
    fun `throttle blocks repeats inside the cooldown`() {
        val t = SkipThrottle(cooldownMs = 1000)
        assertTrue(t.shouldFire("a", 0))
        assertFalse(t.shouldFire("a", 500))
        assertTrue(t.shouldFire("b", 500))
        assertTrue(t.shouldFire("a", 1500))
    }

    @Test
    fun `huge trees are cut off rather than walked forever`() {
        var deep = node(text = "Skip Intro", clickable = true)
        repeat(500) { deep = node(kids = arrayOf(deep)) }
        deep.linkParents(null)
        // Deeper than the walk limit, so not found, and the call returns promptly.
        assertNull(engine.find("com.example.app", deep, en, all).firstOrNull())
    }
}
