package org.vaachak.reader.study

internal enum class Destination(val label: String, val description: String, val icon: Int) {
    TODAY("Today", "Your study goal and upcoming learning activities.", R.drawable.study_home),
    LIBRARY("Library", "Your local academic collection.", R.drawable.study_library),
    NOTES("Notes", "Source-linked notes and annotations.", R.drawable.study_notes),
    TUTOR("Tutor", "Learn at your pace with guided lessons.", R.drawable.study_tutor),
    PRACTICE("Practice", "Flashcards, questions and examinations.", R.drawable.study_practice),
    SETTINGS("Settings", "Manage local profiles and device appearance.", R.drawable.study_settings),
}
