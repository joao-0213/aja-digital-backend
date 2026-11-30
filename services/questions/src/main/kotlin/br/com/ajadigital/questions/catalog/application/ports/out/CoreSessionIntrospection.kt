package br.com.ajadigital.questions.catalog.application.ports.out

interface CoreSessionIntrospection {
    fun requireActiveSession(cookie: String?)

    fun practiceBlocked(
        cookie: String?,
        questionId: String,
    ): Boolean
}
