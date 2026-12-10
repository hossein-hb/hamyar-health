package ir.ArkByte.hamyar;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import org.junit.jupiter.api.Test;

class ApplicationProfileConfigurationTest {
	private static final String DDL_AUTO = "spring.jpa.hibernate.ddl-auto";
	private static final String SHOW_SQL = "spring.jpa.show-sql";

	@Test
	void hibernateOwnsSchemaAndSqlLoggingIsDevOnly() throws IOException {
		Path resources = Path.of("src/main/resources");
		Properties base = load(resources.resolve("application.properties"));
		Properties dev = load(resources.resolve("application-dev.properties"));
		Properties prod = load(resources.resolve("application-prod.properties"));

		assertEquals("validate", base.getProperty(DDL_AUTO));
		assertEquals(1, Files.readAllLines(resources.resolve("application.properties")).stream()
				.filter(line -> line.startsWith(DDL_AUTO + "=")).count());
		assertFalse(base.containsKey(SHOW_SQL));
		assertEquals("${HAMYAR_PAYMENT_MOCK_CALLBACK_BASE_URL:http://localhost:8080}",
				base.getProperty("hamyar.payment.mock.callback-base-url"));
		assertEquals("true", dev.getProperty(SHOW_SQL));
		assertEquals("validate", prod.getProperty(DDL_AUTO));
		assertEquals("false", prod.getProperty(SHOW_SQL));
		assertEquals("true", prod.getProperty("hamyar.auth.cookie-secure"));
		assertEquals("Lax", prod.getProperty("hamyar.auth.cookie-same-site"));
		assertEquals("INFO", prod.getProperty("logging.level.root"));
		assertFalse(prod.containsKey("hamyar.auth.jwt-secret"));
	}

	private Properties load(Path path) throws IOException {
		Properties properties = new Properties();
		try (InputStream input = Files.newInputStream(path)) {
			properties.load(input);
		}
		return properties;
	}
}
