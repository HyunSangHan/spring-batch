/*
 * Copyright 2008-2025 the original author or authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package org.springframework.batch.core.repository.dao;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import org.springframework.batch.core.repository.ExecutionContextSerializer;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * @author Marten Deinum
 * @author Michael Minella
 * @author Mahmoud Ben Hassine
 * @author Hyunsang Han
 */
class JacksonExecutionContextStringSerializerTests {

	private final ExecutionContextSerializer serializer = new JacksonExecutionContextStringSerializer();

	@Test
	void testSetObjectMapper() throws Exception {
		JacksonExecutionContextStringSerializer j = new JacksonExecutionContextStringSerializer();
		j.setObjectMapper(new tools.jackson.databind.json.JsonMapper());

		Map<String, Object> m1 = new HashMap<>();
		m1.put("object1", Arrays.asList("1", "2", "3"));
		m1.put("object2", Long.valueOf(12345));

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		j.serialize(m1, out);

		InputStream in = new ByteArrayInputStream(out.toByteArray());
		Map<String, Object> m2 = j.deserialize(in);

		assertEquals(m1.size(), m2.size());
		assertEquals(12345L, ((Number) m2.get("object2")).longValue());
		assertEquals(Arrays.asList("1", "2", "3"), m2.get("object1"));
	}

	@Test
	void testSerializationOfBasicObjects() throws IOException {

		Map<String, Object> m1 = new HashMap<>();
		m1.put("string", "test");
		m1.put("number", 123);
		m1.put("boolean", true);

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		serializer.serialize(m1, out);

		InputStream in = new ByteArrayInputStream(out.toByteArray());
		Map<String, Object> m2 = serializer.deserialize(in);

		assertEquals(m1, m2);
	}

	@Test
	void testOtherSerializationOfObjects() throws Exception {

		Map<String, Object> m1 = new HashMap<>();
		List<String> list = Arrays.asList("1", "2", "3");
		m1.put("object1", list);
		m1.put("object2", Long.valueOf(12345));

		ByteArrayOutputStream out = new ByteArrayOutputStream();
		serializer.serialize(m1, out);

		InputStream in = new ByteArrayInputStream(out.toByteArray());
		Map<String, Object> m2 = serializer.deserialize(in);

		assertEquals(m1.size(), m2.size());
		assertEquals(12345L, ((Number) m2.get("object2")).longValue());
		assertEquals(list, m2.get("object1"));
	}

}