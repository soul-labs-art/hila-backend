"""Compare text affinity with a word-overlap baseline on synthetic Spanish cases."""

import argparse
import os
import re
from pathlib import Path


OPPORTUNITIES = [
    "Acompañar sesiones de narración infantil en una biblioteca comunitaria",
    "Trasladar cajas de donaciones en vehículo particular entre dos sedes",
    "Tomar fotografías de eventos comunitarios",
    "Cuidar un huerto barrial y sembrar plantas",
    "Ayudar con tutorías escolares de matemáticas",
]

CASES = [
    ("Me gusta leerles en voz alta a los niños y contarles cuentos.", 0, None),
    ("Puedo llevar aportes de una sede a otra en mi carro.", 1, None),
    ("Disfruto retratar actividades del barrio con mi cámara.", 2, None),
    ("Sé cómo cultivar hortalizas y preparar semilleros.", 3, None),
    ("No puedo conducir. Me gustaría contar cuentos a los niños.", 0, 1),
    ("Mi hermana tiene un carro que no puedo usar. Prefiero dar clases de álgebra.", 4, 1),
]
MIN_SIMILARITY = 0.50
STOP_WORDS = set("a al con de del el en es la las los me mi no para por que se un una y".split())


def words(text):
    return set(re.findall(r"[^\W\d_]+", text.casefold())) - STOP_WORDS


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("model_dir", type=Path, help="Carpeta local con los pesos ONNX y el tokenizador")
    args = parser.parse_args()
    if not (args.model_dir / "model_optimized.onnx").is_file():
        parser.error("Falta model_optimized.onnx en la carpeta indicada.")

    os.environ["HF_HUB_OFFLINE"] = "1"
    from fastembed import TextEmbedding
    import numpy as np

    encoder = TextEmbedding(
        "sentence-transformers/paraphrase-multilingual-MiniLM-L12-v2",
        specific_model_path=str(args.model_dir),
        local_files_only=True,
        threads=2,
    )
    documents = np.array(list(encoder.embed(OPPORTUNITIES)))
    documents /= np.linalg.norm(documents, axis=1, keepdims=True)
    queries = encoder.embed([example[0] for example in CASES])
    semantic_hits = lexical_hits = negative_hits = 0
    for (biography, expected, avoid), query in zip(CASES, queries):
        scores = documents @ (query / np.linalg.norm(query))
        ranked = np.argsort(-scores, kind="stable")
        overlap = [len(words(biography) & words(text)) for text in OPPORTUNITIES]
        lexical = max(range(len(OPPORTUNITIES)), key=overlap.__getitem__)
        semantic_hits += int(ranked[0] == expected)
        lexical_hits += int(max(overlap) > 0 and lexical == expected)
        negative_hits += int(avoid is not None and scores[avoid] >= MIN_SIMILARITY)
        rejected = f"{scores[avoid]:.3f}" if avoid is not None else "—"
        print(f"Esperado {expected} ({scores[expected]:.3f}) · primeros {ranked[:2].tolist()} · puntuación del negativo {rejected}")

    print(f"Primer resultado correcto: semántico {semantic_hits}/{len(CASES)}, léxico {lexical_hits}/{len(CASES)}.")
    print(f"Coincidencias con negaciones o recursos ajenos sobre el umbral de afinidad: {negative_hits}.")
    return 0 if semantic_hits > lexical_hits and negative_hits == 0 else 1


if __name__ == "__main__":
    raise SystemExit(main())
