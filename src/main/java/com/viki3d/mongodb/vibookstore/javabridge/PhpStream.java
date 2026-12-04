package com.viki3d.mongodb.vibookstore.javabridge;

import com.mongodb.internal.VisibleForTesting;
import java.io.PrintStream;
import org.json.JSONObject;

/**
 * This class is bridging the MongoDB result to the PHP client.
 */
public class PhpStream {

  static final int JSON_INDENTATION_FACTOR = 4;

  private final PrintStream out;

  /**
   * Prints JSON to standard out for consumption by a PHP shell_exec script.
   * Rule S106 suppress "System.out". It is suppressed because this is IPC, not application
   * logging.
   */
  @SuppressWarnings({"squid:S106"})
  public PhpStream() {
    this(System.out); // NOSONAR
  }

  /**
   * This constructor is primarily used in tests. In production we currently use the default
   * constructor.
   *
   * @param out This is the out-stream where the mongodb output is sent. Php use it as an input.
   */
  public PhpStream(PrintStream out) {
    this.out = out;
  }

  /**
   * This method writes JSON object to the out-stream and terminates the app with the given exit
   * code.
   *
   * @param outputJsonObject The output is in text form as a JSON object.
   * @param exitCode The code which is used to terminate the application.
   */
  public void out(JSONObject outputJsonObject, ExitCode exitCode) {
    out.println(outputJsonObject.toString(JSON_INDENTATION_FACTOR));
    handleExit(exitCode.getValue());
  }

  /**
   * Manages app termination with exit code. We do not exit directly but
   * through this method in order to test it easier with mock.
   *
   * <p>Rule squid:S1147 suppress "Do not exit the JVM"</p>
   *
   * @param code    The system exit code for app termination.
   */
  @Generated
  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  @SuppressWarnings("squid:S1147")
  void handleExit(int code) {
    System.exit(code); // NOSONAR
  }

}
