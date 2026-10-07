package com.joblens;

import com.joblens.support.PostgresTestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@Import(PostgresTestcontainersConfig.class)
@ActiveProfiles("test")
class JoblensApplicationTests {

	@Test
	void contextLoads() {
	}

}
