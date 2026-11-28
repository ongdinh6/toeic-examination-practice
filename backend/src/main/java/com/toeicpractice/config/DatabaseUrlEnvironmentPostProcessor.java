package com.toeicpractice.config;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;
import org.springframework.util.StringUtils;

/**
 * Render gives its PostgreSQL database as {@code DATABASE_URL} ({@code postgresql://user:password@host[:port]/db}),
 * but the JDBC driver needs {@code jdbc:postgresql://host[:port]/db} with the credentials apart. This turns the
 * former into {@code DB_URL}, {@code DB_USERNAME} and {@code DB_PASSWORD}, which {@code application.properties}
 * maps to {@code spring.datasource.*}. Values set explicitly (environment, application-local.properties) win,
 * because this source is added with the lowest precedence. Registered in {@code META-INF/spring.factories}.
 */
public class DatabaseUrlEnvironmentPostProcessor implements EnvironmentPostProcessor {

	static final String SOURCE_NAME = "renderDatabaseUrl";

	@Override
	public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
		String databaseUrl = environment.getProperty("DATABASE_URL");
		if (!StringUtils.hasText(databaseUrl)) {
			return;
		}
		environment.getPropertySources().addLast(new MapPropertySource(SOURCE_NAME, toJdbc(databaseUrl.trim())));
	}

	/** DB_URL / DB_USERNAME / DB_PASSWORD for a {@code postgres[ql]://} URL; a {@code jdbc:} URL is kept as is. */
	static Map<String, Object> toJdbc(String databaseUrl) {
		Map<String, Object> props = new LinkedHashMap<>();
		if (databaseUrl.startsWith("jdbc:")) {
			props.put("DB_URL", databaseUrl);
			return props;
		}
		URI uri = URI.create(databaseUrl);
		String scheme = uri.getScheme();
		if (!"postgres".equals(scheme) && !"postgresql".equals(scheme)) {
			throw new IllegalArgumentException("DATABASE_URL must start with postgresql:// (got " + scheme + "://)");
		}
		StringBuilder jdbc = new StringBuilder("jdbc:postgresql://").append(uri.getHost());
		if (uri.getPort() != -1) {
			jdbc.append(':').append(uri.getPort());
		}
		jdbc.append(uri.getRawPath() == null ? "" : uri.getRawPath());
		if (uri.getRawQuery() != null) {
			jdbc.append('?').append(uri.getRawQuery());
		}
		props.put("DB_URL", jdbc.toString());

		String userInfo = uri.getRawUserInfo();
		if (userInfo != null) {
			int colon = userInfo.indexOf(':');
			props.put("DB_USERNAME", decode(colon < 0 ? userInfo : userInfo.substring(0, colon)));
			if (colon >= 0) {
				props.put("DB_PASSWORD", decode(userInfo.substring(colon + 1)));
			}
		}
		return props;
	}

	private static String decode(String value) {
		return URLDecoder.decode(value, StandardCharsets.UTF_8);
	}

}
