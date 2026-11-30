package br.com.ajadigital.questions.catalog.application.fixtures

import br.com.ajadigital.questions.catalog.adapters.out.persistence.JdbcQuestionCatalog

class ApplicationAdapterDependency(
    private val catalog: JdbcQuestionCatalog,
)
