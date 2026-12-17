package co.hila.api.opportunities;

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class BiographyAffinity {
  private static final int MAX_CACHED_OPPORTUNITIES = 160;
  private static final double MIN_SIMILARITY = 0.50;

  private final String directory;
  private final ReentrantLock inference = new ReentrantLock();
  private final Map<String, double[]> opportunityEmbeddings =
      new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, double[]> entry) {
          return size() > MAX_CACHED_OPPORTUNITIES;
        }
      };

  private HuggingFaceTokenizer tokenizer;
  private OrtEnvironment env;
  private OrtSession session;

  public BiographyAffinity(@Value("${hila.affinity.model-directory:}") String directory) {
    this.directory = directory;
  }

  @PostConstruct
  void load() {
    if (directory.isBlank()) return;
    try {
      Path folder = Path.of(directory);
      Path model = folder.resolve("model_optimized.onnx");
      Path vocabulary = folder.resolve("tokenizer.json");
      if (!Files.isRegularFile(model) || !Files.isRegularFile(vocabulary)) {
        LoggerFactory.getLogger(getClass()).warn("Modelo local de afinidad incompleto");
        return;
      }
      tokenizer = HuggingFaceTokenizer.newInstance(vocabulary, Map.of("maxLength", "128"));
      env = OrtEnvironment.getEnvironment();
      try (var options = new OrtSession.SessionOptions()) {
        options.setIntraOpNumThreads(2);
        options.setInterOpNumThreads(1);
        session = env.createSession(model.toString(), options);
      }
    } catch (Exception | LinkageError failure) {
      LoggerFactory.getLogger(getClass())
          .warn("Afinidad local no disponible: {}", failure.getClass().getSimpleName());
    }
  }

  boolean available() {
    return session != null;
  }

  Map<UUID, Double> score(String biography, Map<UUID, String> opportunities) {
    if (!available() || biography.isBlank() || opportunities.isEmpty() || !inference.tryLock())
      return Map.of();
    try {
      // The biography and its embedding are request-local. Only public opportunity text is cached.
      double[] query = embedding(biography);
      var scores = new HashMap<UUID, Double>();
      for (var opportunity : opportunities.entrySet()) {
        String text = opportunity.getValue();
        double[] candidate = opportunityEmbeddings.get(text);
        if (candidate == null) {
          candidate = embedding(text);
          opportunityEmbeddings.put(text, candidate);
        }
        double similarity = 0;
        for (int i = 0; i < query.length; i++) similarity += query[i] * candidate[i];
        if (similarity >= MIN_SIMILARITY) scores.put(opportunity.getKey(), similarity);
      }
      return scores;
    } catch (OrtException | RuntimeException failure) {
      LoggerFactory.getLogger(getClass())
          .warn("La estimación de afinidad local se omitió: {}", failure.getClass().getSimpleName());
      return Map.of();
    } finally {
      inference.unlock();
    }
  }

  private double[] embedding(String text) throws OrtException {
    var token = tokenizer.encode(text);
    long[] mask = token.getAttentionMask();
    try (var ids = OnnxTensor.createTensor(env, new long[][] {token.getIds()});
        var attention = OnnxTensor.createTensor(env, new long[][] {mask});
        var types = OnnxTensor.createTensor(env, new long[][] {token.getTypeIds()});
        var output = session.run(Map.of(
            "input_ids", ids, "attention_mask", attention, "token_type_ids", types))) {
      float[][] hidden = ((float[][][]) output.get(0).getValue())[0];
      double[] pooled = new double[hidden[0].length];
      for (int word = 0; word < hidden.length; word++) {
        if (mask[word] == 0) continue;
        for (int dim = 0; dim < pooled.length; dim++) pooled[dim] += hidden[word][dim];
      }
      double norm = Math.sqrt(Arrays.stream(pooled).map(value -> value * value).sum());
      if (norm > 0) for (int dim = 0; dim < pooled.length; dim++) pooled[dim] /= norm;
      return pooled;
    }
  }

  @PreDestroy
  void close() throws OrtException {
    try {
      if (session != null) session.close();
    } finally {
      if (tokenizer != null) tokenizer.close();
    }
  }
}
