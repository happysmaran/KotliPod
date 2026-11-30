package com.smaran.kotlipod.core

// Children are built on demand: most submenus are derived from the library and never opened.
class MenuNode private constructor(
    val title: String,
    private val childrenProvider: (() -> List<MenuNode>)?,
    private val selectAction: (() -> Unit)?,
) {
    val hasChildren: Boolean get() = childrenProvider != null
    val isAction: Boolean get() = selectAction != null

    fun children(): List<MenuNode> = childrenProvider?.invoke().orEmpty()

    fun select() {
        selectAction?.invoke()
    }

    companion object {
        fun leaf(title: String) = MenuNode(title, null, null)
        fun branch(title: String, children: () -> List<MenuNode>) = MenuNode(title, children, null)
        fun action(title: String, onSelect: () -> Unit) = MenuNode(title, null, onSelect)
    }
}
