package com.viki3d.mongodb.vibookstore.javabridge;

/**
 * Describes the exit code of a MongoDB query execution.
 */
public enum ExitCode {

  SUCCESS(0),
  ARGUMENTS_MISSING(1),
  CONFIGURATION_FILE_MISSING(2),
  CONFIGURATION_FILE_ERROR(3),
  UNKNOWN_METHOD_NAME(4),
  MONGO_DB_CONNECTION_FAILED(5),
  COUNTRY_PARAMETER_MISSING_OR_AMBIGUOUS(6),
  COUNTRY_PARAMETER_BAD_FORMAT(7),
  AUTHOR_PARAMETERS_MISSING_OR_AMBIGUOUS(8)
  ;

  private final int value;

  ExitCode(int value) {
    this.value = value;
  }

  public int getValue() {
    return this.value;
  }

}
