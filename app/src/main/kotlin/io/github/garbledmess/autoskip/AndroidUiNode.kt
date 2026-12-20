package io.github.garbledmess.autoskip

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import io.github.garbledmess.autoskip.core.JsonUiNode
import io.github.garbledmess.autoskip.core.UiNode

/** Adapts AccessibilityNodeInfo to the core's UiNode. Children and parents are fetched lazily. */
class AndroidUiNode(val info: AccessibilityNodeInfo, private val knownParent: AndroidUiNode? = null) : UiNode {
    override val viewId: String? get() = info.viewIdResourceName
    override val text: String? get() = info.text?.toString()
    override val contentDescription: String? get() = info.contentDescription?.toString()
    override val className: String? get() = info.className?.toString()
    override val isClickable: Boolean get() = info.isClickable
    override val isVisible: Boolean get() = info.isVisibleToUser
    override val isEnabled: Boolean get() = info.isEnabled

    override val parent: UiNode? by lazy { knownParent ?: info.parent?.let { AndroidUiNode(it) } }

    override val children: List<UiNode> by lazy {
        (0 until info.childCount).mapNotNull { i -> info.getChild(i)?.let { AndroidUiNode(it, this) } }
    }

    /** Snapshot for Diagnostics captures (same format the unit tests read). */
    fun toJson(depth: Int = 0): JsonUiNode {
        val r = Rect().also { info.getBoundsInScreen(it) }
        return JsonUiNode(
            viewId = viewId,
            text = text,
            contentDescription = contentDescription,
            className = className,
            isClickable = isClickable,
            isVisible = isVisible,
            isEnabled = isEnabled,
            isFocused = info.isFocused,
            bounds = "${r.left},${r.top},${r.right},${r.bottom}",
            children = if (depth > 80) emptyList() else children.map { (it as AndroidUiNode).toJson(depth + 1) },
        )
    }
}
