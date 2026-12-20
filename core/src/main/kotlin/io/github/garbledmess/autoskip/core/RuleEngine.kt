package io.github.garbledmess.autoskip.core

import java.util.Locale

/** A button worth pressing. [target] is what to click; [matched] is the node whose id/label matched. */
data class Match(
    val type: SkipType,
    val target: UiNode,
    val matched: UiNode,
    val matchedBy: MatchedBy,
    val label: String,
) {
    enum class MatchedBy { VIEW_ID, TEXT, CONTENT_DESCRIPTION }
}

class RuleEngine(private val rules: RuleSet) {

    private val globalAdMarkers = rules.adMarkers.map { it.toRegex(RegexOption.IGNORE_CASE) }

    fun isIgnored(packageName: String): Boolean = packageName in rules.ignoredPackages

    /** The merged rule for each skip type in [packageName]. */
    fun rulesFor(packageName: String): Map<SkipType, SkipRule> {
        val app = rules.apps[packageName]
        val merged = mutableMapOf<SkipType, SkipRule>()
        if (app?.inheritDefaults != false) {
            rules.defaults.forEach { (k, r) -> SkipType.fromKey(k)?.let { merged[it] = r } }
        }
        app?.skips?.forEach { (k, r) ->
            val type = SkipType.fromKey(k) ?: return@forEach
            merged[type] = merged[type]?.plus(r) ?: r
        }
        return merged
    }

    /**
     * Finds at most one button per enabled skip type in the tree under [root].
     * [languages] is tried in order (device language first, then "en").
     * [extraLabels] are user-added labels from settings.
     */
    fun find(
        packageName: String,
        root: UiNode,
        languages: List<String>,
        enabled: Set<SkipType>,
        extraLabels: Map<SkipType, List<String>> = emptyMap(),
    ): List<Match> {
        if (isIgnored(packageName)) return emptyList()
        val perType = rulesFor(packageName).filterKeys { it in enabled }
        if (perType.isEmpty() && extraLabels.isEmpty()) return emptyList()

        val compiled = enabled.mapNotNull { type ->
            val rule = perType[type] ?: SkipRule()
            val labels = (languages + "*").flatMap { rule.text[it].orEmpty() } + extraLabels[type].orEmpty()
            if (labels.isEmpty() && rule.viewIds.isEmpty()) null
            else Compiled(
                type = type,
                viewIds = rule.viewIds.toSet(),
                labels = labels.map(::normalize).filter { it.isNotEmpty() }.toSet(),
                exclude = rule.exclude.map(::normalize).toSet(),
                requireClickable = rule.requireClickable,
            )
        }
        if (compiled.isEmpty()) return emptyList()

        val found = LinkedHashMap<SkipType, Match>()
        walk(root) { node ->
            if (!node.isVisible) return@walk
            for (c in compiled) {
                if (c.type in found) continue
                val hit = c.matchNode(node) ?: continue
                val target = clickTarget(node) ?: if (c.requireClickable) null else node
                if (target != null && target.isEnabled) {
                    found[c.type] = Match(c.type, target, node, hit.first, hit.second)
                }
            }
        }
        return SkipType.entries.mapNotNull { found[it] }
    }

    /** True when text that marks an unskippable ad (e.g. "Ad 1 of 2") is on screen. */
    fun isAdShowing(packageName: String, root: UiNode): Boolean {
        if (isIgnored(packageName)) return false
        val markers = globalAdMarkers + rules.apps[packageName]?.adMarkers.orEmpty().map { it.toRegex(RegexOption.IGNORE_CASE) }
        if (markers.isEmpty()) return false
        var showing = false
        walk(root) { node ->
            if (showing || !node.isVisible) return@walk
            val labels = listOfNotNull(node.text, node.contentDescription).map(::normalize)
            if (labels.any { l -> markers.any { it.matches(l) } }) showing = true
        }
        return showing
    }

    /** True when the screen has text that looks skip-related. Used to decide when to save a capture. */
    fun looksInteresting(root: UiNode): Boolean {
        var hit = false
        walk(root) { node ->
            if (hit) return@walk
            val s = listOfNotNull(node.text, node.contentDescription, node.viewId).joinToString(" ").lowercase(Locale.ROOT)
            if (INTERESTING.any { it in s }) hit = true
        }
        return hit
    }

    private data class Compiled(
        val type: SkipType,
        val viewIds: Set<String>,
        val labels: Set<String>,
        val exclude: Set<String>,
        val requireClickable: Boolean,
    ) {
        fun matchNode(node: UiNode): Pair<Match.MatchedBy, String>? {
            val text = node.text?.let(::normalize)
            val desc = node.contentDescription?.let(::normalize)
            if ((text != null && text in exclude) || (desc != null && desc in exclude)) return null
            val id = node.viewId
            if (id != null && viewIds.isNotEmpty() && viewIds.any { idMatches(id, it) }) {
                return Match.MatchedBy.VIEW_ID to (node.text ?: node.contentDescription ?: id)
            }
            if (text != null && text in labels) return Match.MatchedBy.TEXT to node.text!!
            if (desc != null && desc in labels) return Match.MatchedBy.CONTENT_DESCRIPTION to node.contentDescription!!
            return null
        }
    }

    companion object {
        /** How far up the tree to look for the clickable view that owns a label. */
        const val MAX_ANCESTOR_HOPS = 3
        private const val MAX_NODES = 3000
        private const val MAX_DEPTH = 80
        private val INTERESTING = listOf("skip", "intro", "recap", "credit", "next", "episode", "watching", "advert")

        fun normalize(s: String): String = s
            .replace('\u2019', '\'')
            .replace('\u00A0', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .lowercase(Locale.ROOT)

        fun idMatches(actual: String, wanted: String): Boolean =
            if (':' in wanted) actual == wanted else actual.substringAfter(":id/") == wanted

        fun clickTarget(node: UiNode): UiNode? {
            var cur: UiNode? = node
            var hops = 0
            while (cur != null && hops <= MAX_ANCESTOR_HOPS) {
                if (cur.isClickable) return cur
                cur = cur.parent
                hops++
            }
            return null
        }

        /** Iterative depth-first walk with node and depth limits, so a huge tree can't stall the service. */
        fun walk(root: UiNode, visit: (UiNode) -> Unit) {
            val stack = ArrayDeque<Pair<UiNode, Int>>()
            stack.addLast(root to 0)
            var seen = 0
            while (stack.isNotEmpty() && seen < MAX_NODES) {
                val (node, depth) = stack.removeLast()
                seen++
                visit(node)
                if (depth < MAX_DEPTH) {
                    val kids = node.children
                    for (i in kids.indices.reversed()) stack.addLast(kids[i] to depth + 1)
                }
            }
        }
    }
}
