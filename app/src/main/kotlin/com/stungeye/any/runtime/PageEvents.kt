package com.stungeye.any.runtime

/** A JavaScript dialog the page opened. The page waits until it is answered. */
sealed interface PageDialog {
    val message: String

    data class Alert(override val message: String) : PageDialog

    data class Confirm(override val message: String) : PageDialog

    data class Prompt(override val message: String, val defaultValue: String) : PageDialog
}

/** What an app's page tells Any while it runs. */
interface PageListener {
    /**
     * The page waits until [answer] is called, once: with the text for OK (empty unless a prompt),
     * or null for Cancel.
     */
    fun onDialog(dialog: PageDialog, answer: (String?) -> Unit)

    fun onError(error: PageError)

    /** The page's renderer is gone. The WebView cannot be used again. */
    fun onCrash()

    /** The page's WebView was destroyed, so nothing it waited on can be answered. */
    fun onClosed()
}
