/*
 * Fugueti Launcher, an Android launcher based on Lawnchair.
 * Copyright (C) 2026 Fugueti Launcher contributors
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Ported from Fugueti Launcher (fugueti/launcher) c08f34d1e1c0f4b29f6aa41b438b6c5f230b6005.
 */

package app.upbox.backup.model

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Document

/**
 * Parses XML files from a backup. SharedPreferences never writes a DOCTYPE; a file with one is
 * refused before parsing so a DTD cannot expand entities without limit.
 */
object SafeXml {
    fun parse(file: File): Document {
        val text = file.readText()
        require("<!DOCTYPE" !in text && "<!ENTITY" !in text) { "XML with a DTD refused: ${file.name}" }
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(text.byteInputStream())
    }
}
