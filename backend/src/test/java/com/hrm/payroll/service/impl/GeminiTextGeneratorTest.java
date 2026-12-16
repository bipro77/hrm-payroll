package com.hrm.payroll.service.impl;

import com.hrm.payroll.config.AiProperties;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GeminiTextGeneratorTest {

    private static final String URL = "http://gemini.test/v1beta/models/test-model:generateContent";

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();

    private GeminiTextGenerator generator(boolean enabled, String key) {
        return new GeminiTextGenerator(new AiProperties(
                enabled, key, "test-model", "http://gemini.test", Duration.ofSeconds(1), 1, 1), builder, true);
    }

    @Test
    void sendsTheKeyInAHeaderAndSkipsThoughts() {
        server.expect(requestTo(URL))
                .andExpect(header("x-goog-api-key", "test-key"))
                .andExpect(jsonPath("$.contents[0].parts[0].text").value("facts"))
                .andExpect(jsonPath("$.systemInstruction.parts[0].text").value("explain"))
                .andRespond(withSuccess("""
                        {"candidates":[{"finishReason":"STOP","content":{"parts":[
                          {"text":"thinking...","thought":true},{"text":"Hello."}]}}]}""",
                        MediaType.APPLICATION_JSON));

        assertThat(generator(true, "test-key").generate("explain", "facts")).contains("Hello.");
        server.verify();
    }

    @Test
    void aCutOffAnswerIsNotUsed() {
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"candidates":[{"finishReason":"MAX_TOKENS","content":{"parts":[{"text":"You ta"}]}}]}""",
                MediaType.APPLICATION_JSON));

        assertThat(generator(true, "test-key").generate("explain", "facts")).isEmpty();
    }

    @Test
    void aQuotaErrorIsEmptyNotAnException() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThat(generator(true, "test-key").generate("explain", "facts")).isEmpty();
    }

    @Test
    void aBusyModelIsAskedOnceMore() {
        server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));
        server.expect(requestTo(URL)).andRespond(withSuccess("""
                {"candidates":[{"finishReason":"STOP","content":{"parts":[{"text":"Hello."}]}}]}""",
                MediaType.APPLICATION_JSON));

        assertThat(generator(true, "test-key").generate("explain", "facts")).contains("Hello.");
        server.verify();
    }

    @Test
    void aModelThatStaysBusyIsGivenUpOn() {
        server.expect(ExpectedCount.twice(), requestTo(URL))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertThat(generator(true, "test-key").generate("explain", "facts")).isEmpty();
        server.verify();
    }

    @Test
    void nothingIsSentWhenSwitchedOffOrWithoutAKey() {
        assertThat(generator(false, "test-key").generate("explain", "facts")).isEmpty();
        assertThat(generator(true, "").generate("explain", "facts")).isEmpty();
        server.verify(); // no request was expected
    }
}
