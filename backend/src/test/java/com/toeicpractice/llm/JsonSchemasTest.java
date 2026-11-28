package com.toeicpractice.llm;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.toeicpractice.importing.ExtractionModels.ExtractedPart;

class JsonSchemasTest {

    @Test
    @SuppressWarnings("unchecked")
    void describesNestedRecordsAsStrictObjects() {
        Map<String, Object> schema = JsonSchemas.of(ExtractedPart.class);
        assertEquals("object", schema.get("type"));
        assertEquals(false, schema.get("additionalProperties"));

        Map<String, Object> groups = (Map<String, Object>) ((Map<String, Object>) schema.get("properties")).get("groups");
        assertEquals("array", groups.get("type"));

        Map<String, Object> group = (Map<String, Object>) groups.get("items");
        assertEquals(List.of("groupType", "title", "passage", "pages", "questions"), group.get("required"));

        Map<String, Object> props = (Map<String, Object>) group.get("properties");
        assertEquals("integer", ((Map<String, Object>) ((Map<String, Object>) props.get("pages")).get("items")).get("type"));
        assertEquals(true, ((Map<String, Object>) props.get("groupType")).containsKey("description"));
    }
}
