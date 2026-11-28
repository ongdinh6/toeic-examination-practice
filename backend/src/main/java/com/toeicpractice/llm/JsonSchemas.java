package com.toeicpractice.llm;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonPropertyDescription;

/**
 * Builds a JSON Schema (as nested maps) from a record type: records become objects with every
 * component required, lists become arrays, and {@link JsonPropertyDescription} becomes "description".
 * Enough for the extraction records; not a general-purpose generator.
 */
public final class JsonSchemas {

    private JsonSchemas() {
    }

    public static Map<String, Object> of(Class<?> recordType) {
        return schemaFor(recordType);
    }

    private static Map<String, Object> schemaFor(Type type) {
        Map<String, Object> schema = new LinkedHashMap<>();
        if (type instanceof ParameterizedType p && p.getRawType() == List.class) {
            schema.put("type", "array");
            schema.put("items", schemaFor(p.getActualTypeArguments()[0]));
        } else if (type == String.class) {
            schema.put("type", "string");
        } else if (type == int.class || type == Integer.class || type == long.class || type == Long.class) {
            schema.put("type", "integer");
        } else if (type == boolean.class || type == Boolean.class) {
            schema.put("type", "boolean");
        } else if (type instanceof Class<?> c && c.isRecord()) {
            Map<String, Object> properties = new LinkedHashMap<>();
            List<String> required = new ArrayList<>();
            for (RecordComponent rc : c.getRecordComponents()) {
                Map<String, Object> prop = schemaFor(rc.getGenericType());
                // The annotation does not target record components, so Java places it on the accessor.
                JsonPropertyDescription d = rc.getAccessor().getAnnotation(JsonPropertyDescription.class);
                if (d != null) {
                    prop.put("description", d.value());
                }
                properties.put(rc.getName(), prop);
                required.add(rc.getName());
            }
            schema.put("type", "object");
            schema.put("properties", properties);
            schema.put("required", required);
            schema.put("additionalProperties", false);
        } else {
            throw new IllegalArgumentException("Unsupported type in schema: " + type);
        }
        return schema;
    }
}
