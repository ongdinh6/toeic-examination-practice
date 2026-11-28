package com.toeicpractice.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;

class DatabaseUrlEnvironmentPostProcessorTest {

	@Test
	void renderInternalUrlIsSplitIntoJdbcUrlAndCredentials() {
		Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor
				.toJdbc("postgresql://toeic:s3cr%40t@dpg-abc123-a/toeic_practice");

		assertThat(props).containsEntry("DB_URL", "jdbc:postgresql://dpg-abc123-a/toeic_practice")
				.containsEntry("DB_USERNAME", "toeic")
				.containsEntry("DB_PASSWORD", "s3cr@t");
	}

	@Test
	void portAndQueryAreKept() {
		Map<String, Object> props = DatabaseUrlEnvironmentPostProcessor
				.toJdbc("postgres://u:p@host.render.com:5432/db?sslmode=require");

		assertThat(props).containsEntry("DB_URL", "jdbc:postgresql://host.render.com:5432/db?sslmode=require");
	}

	@Test
	void jdbcUrlIsUsedAsIs() {
		assertThat(DatabaseUrlEnvironmentPostProcessor.toJdbc("jdbc:postgresql://localhost/x"))
				.containsOnly(Map.entry("DB_URL", "jdbc:postgresql://localhost/x"));
	}

	@Test
	void otherSchemesAreRejected() {
		assertThatThrownBy(() -> DatabaseUrlEnvironmentPostProcessor.toJdbc("mysql://u:p@h/db"))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void explicitSettingsWin() {
		StandardEnvironment env = new StandardEnvironment();
		env.getPropertySources().addFirst(new MapPropertySource("test", Map.of(
				"DATABASE_URL", "postgresql://u:p@h/db",
				"DB_PASSWORD", "explicit")));

		new DatabaseUrlEnvironmentPostProcessor().postProcessEnvironment(env, null);

		assertThat(env.getProperty("DB_URL")).isEqualTo("jdbc:postgresql://h/db");
		assertThat(env.getProperty("DB_USERNAME")).isEqualTo("u");
		assertThat(env.getProperty("DB_PASSWORD")).isEqualTo("explicit");
	}

}
