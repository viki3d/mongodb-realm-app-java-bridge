package com.viki3d.mongodb.vibookstore.javabridge;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.ServerApi;
import com.mongodb.ServerApiVersion;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.internal.VisibleForTesting;
import com.mongodb.lang.NonNull;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Properties;
import org.bson.Document;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Provides implementation for executing queries against MongoDB.
 *
 * @author viki3d
 */
public class MongoDbQueryExecutor implements MongoDbQueryExecutable {
  static final String CONFIG_FILE = "vibookstore.properties";
  static final String CONFIG_KEY_CLUSTER_URL = "cluster-url";
  static final String CONFIG_KEY_USERNAME = "username";
  static final String CONFIG_KEY_PASSWORD = "password";
  static final String CONFIG_KEY_DATABASE = "database";
  static final String CONFIG_KEY_COLLECTION = "collection";
  static final String REGEX_COUNTRY = "[A-Z]{3}";
  static final String MONGO_DB_CONNECTION_STRING_TEMPLATE =
      "mongodb+srv://username:password@cluster-url";
  static final String JSON_KEY_ERROR = "error";
  static final String JSON_KEY_USAGE = "usage";
  static final String JSON_KEY_BOOKS = "books";
  static final String JSON_KEY_YEARS = "years";
  static final String JSON_KEY_AUTHORS = "authors";
  static final String JSON_KEY_COUNTRIES = "countries";
  private static final String DB_KEY_ID = "id";
  private static final String DB_KEY_TITLE = "title";
  private static final String DB_KEY_YEAR = "year";
  private static final String DB_KEY_TAGS = "tags";
  static final String DB_KEY_AUTHOR = "author";
  static final String DB_KEY_FIRSTNAME = "firstname";
  static final String DB_KEY_LASTNAME = "lastname";
  static final String DB_KEY_COUNTRY = "country";

  private Properties config;
  private PhpStream phpStream;
  private MongoClient mongoClient;

  /**
   * Default constructor.
   */
  public MongoDbQueryExecutor() {
    config = new Properties();
    phpStream = new PhpStream();
  }

  /**
   * Constructor for testing. Can inject phpStream, which does not halt execution after the output.
   */
  public MongoDbQueryExecutor(Properties config, PhpStream phpStream) {
    this.config = config;
    this.phpStream = phpStream;
  }

  /**
   * Constructor for testing. Can inject configuration mock.
   */
  public MongoDbQueryExecutor(Properties config, PhpStream phpStream, MongoClient mongoClient) {
    this.config = config;
    this.phpStream = phpStream;
    this.mongoClient = mongoClient;
  }

  public Properties getConfig() {
    return config;
  }

  public String getConfigFilename() {
    return CONFIG_FILE;
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  boolean isExternalConfigurationFilePresent() {
    return new File(".", CONFIG_FILE).exists();
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  File getExternalConfigurationFile() {
    return new File(".", CONFIG_FILE);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  void loadConfiguration() {
    if (isExternalConfigurationFilePresent()) {
      // Try to load external configuration file from current folder
      try (FileInputStream fis = new FileInputStream(getExternalConfigurationFile())) {
        config.load(fis);
      } catch (IOException e) {
        String currentPath = Paths.get("").toAbsolutePath().toString();
        phpStream.out(new JSONObject().put(JSON_KEY_ERROR, "Failed to read external config: "
              + currentPath + File.separator + CONFIG_FILE),
            ExitCode.CONFIGURATION_FILE_ERROR);
      }
    } else {
      // Try to load internal configuration file from jar resources folder
      try (InputStream input = Main.class.getClassLoader()
          .getResourceAsStream(getConfigFilename())) {
        if (input == null) {
          phpStream.out(new JSONObject().put(JSON_KEY_ERROR, "Unable to find internal config: "
              + CONFIG_FILE),
              ExitCode.CONFIGURATION_FILE_MISSING);
          return;
        }
        config.load(input);
      } catch (IOException ex) {
        phpStream.out(new JSONObject().put(JSON_KEY_ERROR, "Failed to read internal config: "
            + CONFIG_FILE),
            ExitCode.CONFIGURATION_FILE_ERROR);
      } catch (NullPointerException ex) {
        phpStream.out(new JSONObject().put(JSON_KEY_ERROR, "Internal config is null: "
            + CONFIG_FILE),
            ExitCode.CONFIGURATION_FILE_ERROR);
      }
    }
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  @NonNull MongoDbQuery loadMongDbQuery(String mongDbQueryName) {
    MongoDbQuery mongoDbQuery = MongoDbQuery.GET_ALL_BOOKS;
    try {
      mongoDbQuery = MongoDbQuery.fromString(mongDbQueryName);
    } catch (Exception ex) {
      phpStream.out(
        new JSONObject()
          .put(JSON_KEY_ERROR, "Error: Unknown method name(" + mongDbQueryName + "). See usage.")
          .put(JSON_KEY_USAGE, generateJsonArrayUsage()),
            ExitCode.UNKNOWN_METHOD_NAME
      );
    }
    return mongoDbQuery;
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  String loadCountryParameter(String[] args) {
    if (args.length != 2) {
      phpStream.out(
        new JSONObject()
          .put(JSON_KEY_ERROR, "Country parameter missing or ambiguous. "
          + "Did you pass extra parameter? See usage.")
          .put(JSON_KEY_USAGE, generateJsonArrayUsage()),
            ExitCode.COUNTRY_PARAMETER_MISSING_OR_AMBIGUOUS
      );
    }

    if (!args[1].matches(REGEX_COUNTRY)) {
      phpStream.out(
        new JSONObject()
          .put(JSON_KEY_ERROR, "Country parameter bad format.")
          .put(JSON_KEY_USAGE, generateJsonArrayUsage()),
          ExitCode.COUNTRY_PARAMETER_BAD_FORMAT
      );
    }

    return args[1];
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONArray generateJsonArrayUsage() {
    return
        new JSONArray()
          .put("get-all-books")
          .put("get-all-authors")
          .put("get-all-countries")
          .put("get-authors-by-country <country> (e.g. GBP)")
          .put("get-books-by-author <firstname> <lastname> (e.g. Arthur Hailey)")
          .put("get-count-of-books-per-author")
          .put("get-count-of-books-per-year");
  }

  @Override
  public void execute(String[] args) {

  }

}
