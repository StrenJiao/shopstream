package hu.unimiskolc.dwa.shopstream.searchservice.document;

import org.junit.jupiter.api.Test;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.FieldType;

import static org.assertj.core.api.Assertions.assertThat;

class ProductDocumentMappingTest {

    @Test
    void declaresTheRequiredExplicitMapping() throws Exception {
        Document document = ProductDocument.class.getAnnotation(Document.class);
        assertThat(document.indexName()).isEqualTo("products");

        assertThat(fieldType("name")).isEqualTo(FieldType.Text);
        assertThat(fieldType("description")).isEqualTo(FieldType.Text);
        assertThat(fieldType("category")).isEqualTo(FieldType.Keyword);
        assertThat(fieldType("price")).isEqualTo(FieldType.Double);
        assertThat(fieldType("stock")).isEqualTo(FieldType.Integer);
    }

    private FieldType fieldType(String name) throws Exception {
        java.lang.reflect.Field field = ProductDocument.class.getDeclaredField(name);
        return field.getAnnotation(org.springframework.data.elasticsearch.annotations.Field.class).type();
    }
}
