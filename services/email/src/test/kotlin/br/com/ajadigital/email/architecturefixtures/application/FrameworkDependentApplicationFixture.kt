package br.com.ajadigital.email.architecturefixtures.application

import org.springframework.jdbc.core.JdbcTemplate

class FrameworkDependentApplicationFixture(
    private val jdbc: JdbcTemplate,
)
