package com.viki3d.mongodb.vibookstore.javabridge;

import com.mongodb.ConnectionString;
import com.mongodb.MongoClientSettings;
import com.mongodb.ServerApi;
import com.mongodb.ServerApiVersion;
import com.mongodb.client.AggregateIterable;
import com.mongodb.client.DistinctIterable;
import com.mongodb.client.FindIterable;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import com.mongodb.client.MongoCollection;
import com.mongodb.client.MongoDatabase;
import com.mongodb.client.model.Accumulators;
import com.mongodb.client.model.Aggregates;
import com.mongodb.client.model.Filters;
import com.mongodb.client.model.Sorts;
import com.mongodb.internal.VisibleForTesting;
import com.mongodb.lang.NonNull;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Properties;
import org.bson.Document;
import org.bson.conversions.Bson;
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
    return new File(".", CONFIG_FILE).exists(); // java.io
    //return Files.isRegularFile(Paths.get(".", CONFIG_FILE)); // java.nio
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
  String[] loadAuthorNames(String[] args) {
    if (args.length != 2 && args.length != 3) {
      phpStream.out(
        new JSONObject()
          .put(JSON_KEY_ERROR, "Author parameters missing or ambiguous. Missing or extra parameter?"
            + " See usage.")
          .put(JSON_KEY_USAGE, generateJsonArrayUsage()),
          ExitCode.AUTHOR_PARAMETERS_MISSING_OR_AMBIGUOUS
      );
      return new String[] {};
    }

    String authorFirstname = args[1];
    String authorLastname = args.length == 3 ? args[2] : "";
    return new String[] { authorFirstname, authorLastname};
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  MongoClient createMongoClient(MongoClientSettings mongoClientSettings) {
    return MongoClients.create(mongoClientSettings);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  @NonNull MongoCollection<Document> loadMongoCollection(String collectionName) {
    MongoCollection<Document> collection;

    // Prepare connection string
    String connectionString = MONGO_DB_CONNECTION_STRING_TEMPLATE
        .replace(CONFIG_KEY_USERNAME, config.getProperty(CONFIG_KEY_USERNAME))
        .replace(CONFIG_KEY_PASSWORD, config.getProperty(CONFIG_KEY_PASSWORD))
        .replace(CONFIG_KEY_CLUSTER_URL, config.getProperty(CONFIG_KEY_CLUSTER_URL));

    ConnectionString mongoConnectionString = new ConnectionString(connectionString);
    MongoClientSettings mongoClientSettings = MongoClientSettings.builder()
        .applyConnectionString(mongoConnectionString)
        .serverApi(ServerApi.builder()
        .version(ServerApiVersion.V1).build())
        .build();

    try {
      // Initialize client. Might throw an exception if the connection string is malformed
      mongoClient = createMongoClient(mongoClientSettings);

      // Initialize database
      MongoDatabase database = mongoClient.getDatabase(config.getProperty(CONFIG_KEY_DATABASE));

      // Initialize collection (table)
      collection = database.getCollection(collectionName);
    } catch (Exception e) {
      if (mongoClient != null) {
        mongoClient.close();
      }

      phpStream.out(new JSONObject().put(JSON_KEY_ERROR, "MongoDb failed to connect "
          + config.getProperty(CONFIG_KEY_CLUSTER_URL)),
          ExitCode.MONGO_DB_CONNECTION_FAILED);

      // Java compiler is not smart enough to catch that we already exit, so throw:
      throw new IllegalStateException("Process already terminated with System.exit(4)");
    }
    return collection;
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

    if (args.length == 0) {
      phpStream.out(
        new JSONObject()
           .put(JSON_KEY_ERROR, "Arguments missing. See usage.")
           .put(JSON_KEY_USAGE, generateJsonArrayUsage()),
          ExitCode.ARGUMENTS_MISSING
      );
    } else {
      JSONObject jsonOutput = new JSONObject();
      loadConfiguration();
      MongoDbQuery mongoDbQuery = loadMongDbQuery(args[0]);
      String mongoDbCollectionName = config.getProperty(CONFIG_KEY_COLLECTION);
      MongoCollection<Document> collection = loadMongoCollection(mongoDbCollectionName);

      switch (mongoDbQuery) {
        case GET_ALL_BOOKS:
          jsonOutput = getAllBooks(collection);
          break;
        case GET_ALL_AUTHORS:
          jsonOutput = getAllAuthors(collection);
          break;
        case GET_ALL_COUNTRIES:
          jsonOutput = getAllCountries(collection);
          break;
        case GET_AUTHORS_BY_COUNTRY:
          String country = loadCountryParameter(args);
          jsonOutput = getAuthorsByCountry(collection, country);
          break;
        case GET_BOOKS_BY_AUTHOR:
          String[] authorNames = loadAuthorNames(args);
          String firstname = authorNames[0];
          String lastname = authorNames[1];
          jsonOutput = getBooksByAuthor(collection, firstname, lastname);
          break;
        case GET_COUNT_OF_BOOKS_PER_AUTHOR:
          jsonOutput = getCountOfBooksPerAuthor(collection);
          break;
        case GET_COUNT_OF_BOOKS_PER_YEAR:
          jsonOutput = getCountOfBooksPerYear(collection);
          break;
        default:
          // default case is handled in method: loadMongDbQuery(String mongDbQueryName)
          int testDefaultCase = 999999;
      }

      if (mongoClient != null) {
        mongoClient.close();
      }

      phpStream.out(jsonOutput, ExitCode.SUCCESS);
    }

  }

  /**
   * The mongoDocument.toJson() returns String with unwanted fields. So we need this custom method
   * to prepare exactly what we need.
   *
   * @param mongoDocument The MongoDB document, holding a book, which we will extract later as JSON.
   *
   * @return A JSON object, representing a book.
   */
  private JSONObject prepareBook(Document mongoDocument) {
    return new JSONObject()
        .put(DB_KEY_ID, mongoDocument.get(DB_KEY_ID))
        .put(DB_KEY_TITLE, mongoDocument.get(DB_KEY_TITLE))
        .put(DB_KEY_YEAR, mongoDocument.get(DB_KEY_YEAR))
        .put(DB_KEY_TAGS, mongoDocument.get(DB_KEY_TAGS))
        .put(DB_KEY_AUTHOR, mongoDocument.get(DB_KEY_AUTHOR));
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getAllBooks(MongoCollection<Document> collection) {

    // Retrieve books
    FindIterable<Document> tableRecords = collection.find();

    // Create books array; mongoDocument.toJson() returns String with unwanted fields
    JSONArray booksArr = new JSONArray();
    JSONObject book;
    for (Document mongoDocument : tableRecords) {
      book = prepareBook(mongoDocument);
      booksArr.put(book);
    }

    return new JSONObject().put(JSON_KEY_BOOKS, booksArr);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getAllAuthors(MongoCollection<Document> collection) {

    // Retrieve authors
    DistinctIterable<Document> authorsRecords = collection.distinct(DB_KEY_AUTHOR, Document.class);

    // Create authors array
    JSONArray authorsArr = new JSONArray();
    JSONObject author;
    for (Document mongoDocument : authorsRecords) {
      author = new JSONObject()
         .put(DB_KEY_FIRSTNAME, mongoDocument.get(DB_KEY_FIRSTNAME))
         .put(DB_KEY_LASTNAME, mongoDocument.get(DB_KEY_LASTNAME))
         .put(DB_KEY_COUNTRY, mongoDocument.get(DB_KEY_COUNTRY))
      ;
      authorsArr.put(author);
    }

    return new JSONObject().put(JSON_KEY_AUTHORS, authorsArr);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getAllCountries(MongoCollection<Document> collection) {

    // Retrieve authors by find distinct "author.country"
    DistinctIterable<String> countriesRecords =
        collection.distinct(DB_KEY_AUTHOR.concat(".").concat(DB_KEY_COUNTRY), String.class);

    // Add countries to JSON array
    JSONArray countriesArr = new JSONArray();
    for (String c : countriesRecords) {
      countriesArr.put(c);
    }

    return new JSONObject().put(JSON_KEY_COUNTRIES, countriesArr);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getAuthorsByCountry(MongoCollection<Document> collection, String country) {
    // Define filter "author.country"
    Bson filter = Filters.eq(DB_KEY_AUTHOR.concat(".").concat(DB_KEY_COUNTRY), country);

    // Retrieve authors with our filter
    DistinctIterable<Document> authorsByCountry =
        collection.distinct(DB_KEY_AUTHOR, filter, Document.class);

    // Add authors to a JSON array
    JSONArray authors = new JSONArray();
    for (Document a : authorsByCountry) {
      authors.put(a);
    }

    return new JSONObject().put(JSON_KEY_AUTHORS, authors);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getBooksByAuthor(MongoCollection<Document> collection, String firstname,
      String lastname) {

    // Define filter
    Bson filter = Filters.or(Filters.eq("author.firstname", firstname),
          Filters.eq("lastname", lastname));

    // Run query with our filter
    FindIterable<Document> booksByAuthor = collection.find(filter);

    // Create books array
    JSONArray booksArr = new JSONArray();
    JSONObject book;
    for (Document mongoDocument : booksByAuthor) {
      book = prepareBook(mongoDocument);
      booksArr.put(book);
    }

    return new JSONObject().put(JSON_KEY_BOOKS, booksArr);
  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getCountOfBooksPerAuthor(MongoCollection<Document> collection) {

    AggregateIterable<Document> aggregateIterable =
        collection.aggregate(Arrays.asList(
        Aggregates.group("$author", Accumulators.sum("booksForThisAuthor", 1)),
        Aggregates.sort(Sorts.descending("booksForThisAuthor"))
    ));

    JSONObject author;
    JSONObject authorBooks;
    JSONArray arr = new JSONArray();
    for (Document document : aggregateIterable) {
      Document authorDocument = (Document) document.get("_id");

      author = new JSONObject()
          .put("firstname", authorDocument.get("firstname"))
          .put("lastname", authorDocument.get("lastname"))
          .put("country", authorDocument.get("country"));

      authorBooks = new JSONObject()
          .put("author", author)
          .put("booksForThisAuthor", document.getInteger("booksForThisAuthor"));

      arr.put(authorBooks);
    }

    return new JSONObject().put(JSON_KEY_AUTHORS, arr);

  }

  @VisibleForTesting(otherwise = VisibleForTesting.AccessModifier.PRIVATE)
  JSONObject getCountOfBooksPerYear(MongoCollection<Document> collection) {
    // Aggregate number of books per year for each book in the collection (table)
    AggregateIterable<Document> aggregateIterable =
        collection.aggregate(Arrays.asList(
        Aggregates.group("$year", Accumulators.sum("booksForThisYear", 1)),
        // Sort by year, which is "_id"
        Aggregates.sort(Sorts.ascending("_id"))
    ));

    // Add books to a JSON array
    JSONArray jsonArr = new JSONArray();
    JSONObject yearBook;
    for (Document doc : aggregateIterable) {
      yearBook = new JSONObject()
          .put("year", doc.getInteger("_id"))
          .put("booksForThisYear", doc.getInteger("booksForThisYear"));
      jsonArr.put(yearBook);
    }

    return new JSONObject().put(JSON_KEY_YEARS, jsonArr);
  }

}
