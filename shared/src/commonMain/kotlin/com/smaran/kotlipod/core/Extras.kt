package com.smaran.kotlipod.core

data class Note(val name: String, val text: String)

data class Photo(val name: String, val path: String)

data class Contact(val name: String, val phones: List<String>, val emails: List<String>) {
    fun details(): String = (phones.map { "phone: $it" } + emails.map { "email: $it" }).joinToString("\n")
}
