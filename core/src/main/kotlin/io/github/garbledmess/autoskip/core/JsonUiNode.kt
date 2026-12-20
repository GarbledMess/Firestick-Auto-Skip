package io.github.garbledmess.autoskip.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.Json

/**
 * The screen-capture format the app writes from Diagnostics. Captures from a real
 * Fire TV can be dropped into core/src/test/resources/fixtures and used as tests.
 */
@Serializable
data class Capture(
    val packageName: String,
    val capturedAt: String? = null,
    val appVersion: String? = null,
    val root: JsonUiNode,
) {
    fun linkParents(): Capture { root.linkParents(null); return this }

    companion object {
        private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }
        fun parse(text: String): Capture = json.decodeFromString(serializer(), text).linkParents()
        fun encode(capture: Capture): String = json.encodeToString(serializer(), capture)
    }
}

@Serializable
data class JsonUiNode(
    override val viewId: String? = null,
    override val text: String? = null,
    override val contentDescription: String? = null,
    override val className: String? = null,
    override val isClickable: Boolean = false,
    override val isVisible: Boolean = true,
    override val isEnabled: Boolean = true,
    val isFocused: Boolean = false,
    val bounds: String? = null,
    override val children: List<JsonUiNode> = emptyList(),
) : UiNode {
    @Transient
    private var parentRef: JsonUiNode? = null
    override val parent: UiNode? get() = parentRef

    fun linkParents(parent: JsonUiNode?) {
        parentRef = parent
        children.forEach { it.linkParents(this) }
    }
}
