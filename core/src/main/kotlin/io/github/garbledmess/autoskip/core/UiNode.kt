package io.github.garbledmess.autoskip.core

/**
 * A read-only view of one node in another app's UI tree. The Android app adapts
 * AccessibilityNodeInfo to this; tests and captured screen dumps use [JsonUiNode].
 * Keeping it free of Android types lets the matching logic run in plain JVM tests.
 */
interface UiNode {
    val viewId: String?
    val text: String?
    val contentDescription: String?
    val className: String?
    val isClickable: Boolean
    val isVisible: Boolean
    val isEnabled: Boolean
    val parent: UiNode?
    val children: List<UiNode>
}
