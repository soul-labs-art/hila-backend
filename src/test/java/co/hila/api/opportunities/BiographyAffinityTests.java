package co.hila.api.opportunities;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;

class BiographyAffinityTests {
  @Test
  @EnabledIfEnvironmentVariable(named = "HILA_AFFINITY_TEST_MODEL", matches = ".+")
  void readsLocalWeightsAndFindsAParaphrase() throws Exception {
    var affinity = new BiographyAffinity(System.getenv("HILA_AFFINITY_TEST_MODEL"));
    try {
      affinity.load();
      assertTrue(affinity.available());
      UUID reading = UUID.randomUUID();
      UUID driving = UUID.randomUUID();
      var scores = affinity.score("Me gusta leerles en voz alta a los niños y contarles cuentos.",
          Map.of(reading, "Acompañar sesiones de narración infantil en una biblioteca comunitaria",
              driving, "Trasladar cajas de donaciones en vehículo particular entre dos sedes"));
      assertTrue(scores.containsKey(reading));
      assertTrue(scores.get(reading) > scores.getOrDefault(driving, 0.0));
    } finally {
      affinity.close();
    }
  }
}
