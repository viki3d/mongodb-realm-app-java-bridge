package com.viki3d.mongodb.vibookstore.javabridge;

import static com.github.stefanbirkner.systemlambda.SystemLambda.catchSystemExit;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.spy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.util.function.Supplier;
import org.json.JSONObject;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class PhpStreamUnitTest {

  private ByteArrayOutputStream outputBuffer;
  private PhpStream classUnderTest;

  @BeforeEach
  void setUp() {
    outputBuffer = new ByteArrayOutputStream();
    classUnderTest = spy(new PhpStream(new PrintStream(outputBuffer)));
  }

  @Test
  @DisplayName("Should instantiate with default out stream")
  void shouldInstantiateWithDefaultOutStream_whenInstantiate_givenDefaultConstructor() {
    // given
    // when
    PhpStream actual = new PhpStream(); // ensure test-coverage on default constructor

    // then
    assertThat(actual).isNotNull();
  }

  @Test
  @DisplayName("Should print formatted JSON to the stream")
  void shouldPrintFormattedJson_whenOut_givenSuccess() {
    // given
    JSONObject givenJson = new JSONObject();
    givenJson.put("status", "success");
    givenJson.put("data", 123);
    ExitCode givenExitCode = ExitCode.SUCCESS;

    doNothing().when(classUnderTest).handleExit(anyInt());

    // when
    String actual = ((Supplier<String>) () -> {
      classUnderTest.out(givenJson, givenExitCode);
      return outputBuffer.toString();
    }).get();

    // then
    assertThat(actual)
      .contains("\"status\": \"success\"")
      .contains("\"data\": 123")
        .contains("    "); // Verifies the indentation of 4 spaces
  }

  @Test
  void shouldExitWithCode_whenHandleExit_givenExitCode() throws Exception {
    // given
    // when
    int statusCode = catchSystemExit(() -> {
      classUnderTest.handleExit(42);
    });

    // then
    assertThat(statusCode).isEqualTo(42);
  }

}
