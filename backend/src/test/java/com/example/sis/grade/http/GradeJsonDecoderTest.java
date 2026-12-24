package com.example.sis.grade.http;
import static org.junit.jupiter.api.Assertions.*;
import com.example.sis.api.contract.ApiFailure;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GradeJsonDecoderTest {
    final GradeJsonDecoder decoder=new GradeJsonDecoder();
    @ParameterizedTest @ValueSource(strings={"{}","null","[]","{","{}{}","{\"value\":null}","{\"value\":\"70\"}","{\"value\":-0.01}","{\"value\":100.01}","{\"value\":1.001}","{\"value\":1.230}","{\"value\":0.000}","{\"value\":70,\"version\":null}","{\"value\":70,\"version\":1.0}","{\"value\":70,\"version\":-1}","{\"value\":70,\"version\":2147483648}","{\"value\":70,\"reason\":null}","{\"value\":70,\"status\":\"DRAFT\"}","{\"value\":70,\"studentId\":1}","{\"value\":70,\"value\":80}"})
    void rejectsMalformedCoercedOverpreciseAndInjectedValues(String body){assertThrows(ApiFailure.class,()->decoder.upsert(body));}
    @ParameterizedTest @ValueSource(strings={"{}","null","{\"version\":null}","{\"version\":\"0\"}","{\"version\":0.1}","{\"version\":0,\"reason\":\"x\"}","{\"version\":0,\"version\":1}"})
    void publicationIsExactlyOneRequiredInteger(String body){assertThrows(ApiFailure.class,()->decoder.publication(body));}
    @Test void preservesValidExactDecimalAndVersion(){var r=decoder.upsert("{\"value\":99.99,\"version\":0,\"reason\":\" correction \"}");assertEquals("99.99",r.value().toPlainString());assertEquals(0,r.version());assertEquals(" correction ",r.reason());assertNull(decoder.upsert("{\"value\":0}").version());assertEquals(0,decoder.publication("{\"version\":0}").version());}
    @Test void rejectsNulReasonBeforeCallingTheGradeService() {
        for(String reason:new String[]{"\u0000", "before\u0000after", "\u0000end", "start\u0000"}) {
            String body=tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(java.util.Map.of("value",80,"version",1,"reason",reason));
            assertThrows(ApiFailure.class,()->decoder.upsert(body));
        }
        assertThrows(ApiFailure.class,()->decoder.upsert("{\"value\":80,\"version\":1,\"reason\":\"raw"+(char)0+"nul\"}"));
    }
    @Test void preservesUnicodeAndOtherCharactersWithoutACharacterPolicy() {
        for(String reason:new String[]{"修正📌 Düzeltme: ١", "e\u0301", "\u200b\ufeff", "a\u0001b", "literal\\u0000"}) {
            String body=tools.jackson.databind.json.JsonMapper.builder().build().writeValueAsString(java.util.Map.of("value",80,"version",1,"reason",reason));
            assertEquals(reason,decoder.upsert(body).reason());
        }
    }
}
