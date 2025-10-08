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

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JacksonAnnotation;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonTypeInfo;
import org.jspecify.annotations.NullUnmarked;
import tools.jackson.core.JsonGenerator;
import tools.jackson.core.JsonParser;
import tools.jackson.core.type.TypeReference;
import tools.jackson.core.type.WritableTypeId;
import tools.jackson.databind.DatabindContext;
import tools.jackson.databind.DeserializationConfig;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MapperFeature;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.cfg.MapperConfig;
import tools.jackson.databind.deser.std.StdDeserializer;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;
import tools.jackson.databind.jsontype.NamedType;
import tools.jackson.databind.jsontype.PolymorphicTypeValidator;
import tools.jackson.databind.jsontype.TypeIdResolver;
import tools.jackson.databind.jsontype.TypeResolverBuilder;
import tools.jackson.databind.jsontype.TypeSerializer;
import tools.jackson.databind.jsontype.impl.StdTypeResolverBuilder;
import tools.jackson.databind.module.SimpleModule;
import tools.jackson.databind.ser.std.StdSerializer;

import org.springframework.batch.core.job.parameters.JobParameter;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.repository.ExecutionContextSerializer;
import org.springframework.core.annotation.AnnotationUtils;
import org.springframework.util.Assert;

import static tools.jackson.core.JsonToken.START_OBJECT;

/**
 * Implementation that uses Jackson3 to provide (de)serialization.
 * <p>
 * By default, this implementation trusts a limited set of classes to be deserialized from
 * the execution context. If a class is not trusted by default and is safe to deserialize,
 * you can add it to the base set of trusted classes at
 * {@link JacksonExecutionContextStringSerializer construction time} or provide an
 * explicit mapping using Jackson annotations, as shown in the following example:
 *
 * <pre class="code">
 *     &#064;JsonTypeInfo(use = JsonTypeInfo.Id.CLASS)
 *     public class MyTrustedType implements Serializable {
 *
 *     }
 * </pre>
 *
 * It is also possible to provide a custom {@link ObjectMapper} with a mixin for the
 * trusted type:
 *
 * <pre class="code">
 *     ObjectMapper objectMapper = new ObjectMapper();
 *     objectMapper.addMixIn(MyTrustedType.class, Object.class);
 *     JacksonExecutionContextStringSerializer serializer = new JacksonExecutionContextStringSerializer();
 *     serializer.setObjectMapper(objectMapper);
 *     // register serializer in JobRepositoryFactoryBean
 * </pre>
 *
 * If the (de)serialization is only done by a trusted source, you can also enable default
 * typing:
 *
 * <pre class="code">
 *     PolymorphicTypeValidator polymorphicTypeValidator = .. // configure your trusted PolymorphicTypeValidator
 *     ObjectMapper objectMapper = new ObjectMapper();
 *     objectMapper.activateDefaultTyping(polymorphicTypeValidator);
 *     JacksonExecutionContextStringSerializer serializer = new JacksonExecutionContextStringSerializer();
 *     serializer.setObjectMapper(objectMapper);
 *     // register serializer in JobRepositoryFactoryBean
 * </pre>
 *
 * @author Marten Deinum
 * @author Mahmoud Ben Hassine
 * @author Hyunsang Han
 * @since 6.0
 * @see ExecutionContextSerializer
 */
@NullUnmarked
public class JacksonExecutionContextStringSerializer implements ExecutionContextSerializer {

	private static final String IDENTIFYING_KEY_NAME = "identifying";

	private static final String TYPE_KEY_NAME = "type";

	private static final String VALUE_KEY_NAME = "value";

	private ObjectMapper objectMapper;

	/**
	 * Create a new {@link JacksonExecutionContextStringSerializer}.
	 */
	public JacksonExecutionContextStringSerializer() {
		this(new String[0]);
	}

	/**
	 * Create a new {@link JacksonExecutionContextStringSerializer}.
	 * @param trustedClassNames fully qualified names of classes that are safe to
	 * deserialize from the execution context and which should be added to the default set
	 * of trusted classes.
	 */
	public JacksonExecutionContextStringSerializer(String... trustedClassNames) {
		this.objectMapper = JsonMapper.builder()
			.configure(MapperFeature.DEFAULT_VIEW_INCLUSION, false)
			.configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, true)
			.addModule(new JobParametersModule())
			.build();
	}

	public void setObjectMapper(ObjectMapper objectMapper) {
		Assert.notNull(objectMapper, "ObjectMapper must not be null");
		this.objectMapper = objectMapper;
	}

	@Override
	public Map<String, Object> deserialize(InputStream in) throws IOException {
		TypeReference<HashMap<String, Object>> typeRef = new TypeReference<>() {
		};
		return objectMapper.readValue(in, typeRef);
	}

	@Override
	public void serialize(Map<String, Object> context, OutputStream out) throws IOException {
		Assert.notNull(context, "A context is required");
		Assert.notNull(out, "An OutputStream is required");

		objectMapper.writeValue(out, context);
	}

	// BATCH-2680
	/**
	 * Custom Jackson module to support {@link JobParameter} and {@link JobParameters}
	 * serialization and deserialization.
	 */
	private class JobParametersModule extends SimpleModule {

		private static final long serialVersionUID = 1L;

		private JobParametersModule() {
			super("Job parameters module");
			setMixInAnnotation(JobParameters.class, JobParametersMixIn.class);
			addDeserializer(JobParameter.class, new JobParameterDeserializer());
			addSerializer(JobParameter.class, new JobParameterSerializer(JobParameter.class));
		}

		@SuppressWarnings("unused")
		private abstract static class JobParametersMixIn {

			@JsonIgnore
			abstract boolean isEmpty();

			@JsonIgnore
			abstract Map<String, JobParameter<?>> getIdentifyingParameters();

		}

		private static class JobParameterSerializer extends StdSerializer<JobParameter> {

			protected JobParameterSerializer(Class<JobParameter> type) {
				super(type);
			}

			@Override
			public void serializeWithType(JobParameter value, JsonGenerator gen, SerializationContext context,
					TypeSerializer typeSer) {
				WritableTypeId typeId = typeSer.typeId(value, START_OBJECT);
				typeSer.writeTypePrefix(gen, context, typeId);
				serialize(value, gen, context);
				typeSer.writeTypeSuffix(gen, context, typeId);
			}

			@Override
			public void serialize(JobParameter jobParameter, JsonGenerator jsonGenerator,
					SerializationContext serializationContext) {
				jsonGenerator.writeName(VALUE_KEY_NAME);
				jsonGenerator.writePOJO(jobParameter.getValue());
				jsonGenerator.writeName(TYPE_KEY_NAME);
				jsonGenerator.writePOJO(jobParameter.getType().getName());
				jsonGenerator.writeName(IDENTIFYING_KEY_NAME);
				jsonGenerator.writePOJO(jobParameter.isIdentifying());
			}

		}

		private class JobParameterDeserializer extends StdDeserializer<JobParameter> {

			private static final long serialVersionUID = 1L;

			JobParameterDeserializer() {
				super(JobParameter.class);
			}

			@SuppressWarnings(value = { "unchecked", "rawtypes" })
			@Override
			public JobParameter deserialize(JsonParser parser, DeserializationContext context) {
				JsonNode node = parser.readValueAsTree();
				boolean identifying = node.get(IDENTIFYING_KEY_NAME).asBoolean();
				String type = node.get(TYPE_KEY_NAME).asText();
				JsonNode value = node.get(VALUE_KEY_NAME);
				try {
					Class<?> parameterType = Class.forName(type);
					Object typedValue = objectMapper.convertValue(value, parameterType);
					return new JobParameter(typedValue, parameterType, identifying);
				}
				catch (ClassNotFoundException e) {
					throw new RuntimeException("Unable to deserialize job parameter " + value.asText(), e);
				}
			}

		}

	}

}