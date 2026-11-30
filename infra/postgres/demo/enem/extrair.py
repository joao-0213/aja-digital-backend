"""Reconstrói os dois CSVs usados pelo seed. Requer Python 3.10+."""
import argparse
import base64
import csv
import hashlib
import io
import json
import re
import shutil
import statistics
import tempfile
import urllib.request
import zipfile
from collections import Counter
from pathlib import Path

HERE = Path(__file__).resolve().parent
REV = "938c56fbd3b391e03d93316c920a90c3e54842e5"
AREAS = ("LC", "CH", "CN", "MT")
LEVELS = ("easy", "medium", "hard")


def require(condition, message):
    if not condition:
        raise ValueError(message)


def cached(cache, name, url):
    target = cache / name
    if not target.exists():
        with tempfile.NamedTemporaryFile(dir=cache, delete=False) as stream:
            partial = Path(stream.name)
        try:
            with urllib.request.urlopen(url, timeout=90) as response, partial.open("wb") as out:
                shutil.copyfileobj(response, out)
            partial.replace(target)
        finally:
            partial.unlink(missing_ok=True)
    return target


def plain(s):
    s = re.sub(r'!\[[^\]]*\]\([^)]+\)', '', s or '')
    s = re.sub(r'\[([^\]]+)\]\(https?://[^)]*\)', r'\1', s)
    s = re.sub(r'(?<!\w)_([^_]+)_(?!\w)', r'\1', s.replace('**', ''))
    s = s.replace(r'\[', '[').replace(r'\]', ']').replace('\xa0', ' ').replace('*   ', '• ')
    return re.sub(r'\n{3,}', '\n\n', s.strip())


def corrected(text, edits):
    # Os deslocamentos referem-se à transcrição cujo hash foi conferido.
    for index, before, after in reversed(edits):
        require(text[index:index+len(before)] == before, "Revisão incompatível com a fonte")
        text = text[:index] + after + text[index+len(before):]
    return '\n'.join(line.rstrip() for line in text.splitlines()).strip()


def read_items(cache, year, digest):
    url = f"https://zenodo.org/records/18801899/files/{year}%20ITENS%20PROVA%20ENEM.csv?download=1"
    raw = cached(cache, f"items-{year}.csv", url).read_bytes()
    require(hashlib.sha256(raw).hexdigest() == digest, f"Hash da tabela de itens de {year}")
    return list(csv.DictReader(io.StringIO(raw.decode('latin-1')), delimiter=';'))


def position(r, year):
    n = int(r["CO_POSICAO"])
    if year == "2017":
        # Em 2017 a numeração é relativa à área, com dois blocos de língua estrangeira.
        return n + {"LC": -5 if n > 5 else 0, "CH": 45, "CN": 90, "MT": 135}[r["SG_AREA"]]
    return n


def write_csv(path, fields, records):
    with path.open("w", encoding="utf-8", newline="") as out:
        writer = csv.DictWriter(out, fields, lineterminator="\n")
        writer.writeheader()
        writer.writerows(records)


def build(cache, output):
    cache.mkdir(exist_ok=True, parents=True)
    output.mkdir(exist_ok=True, parents=True)
    sources = json.loads((HERE / "fontes.json").read_text(encoding="utf-8"))
    changes = json.loads((HERE / "ajustes.json").read_text(encoding="utf-8"))
    with (HERE / "curadoria.psv").open(encoding="utf-8", newline='') as f:
        selected = list(csv.DictReader(f, delimiter='|'))
    items = {y: read_items(cache, y, s["itens_sha256"]) for y, s in sources.items()}
    archive = cached(cache, "transcriptions.zip", f"https://codeload.github.com/yunger7/enem-api/zip/{REV}")
    batch, images = [], []
    with zipfile.ZipFile(archive) as z:
        for row in selected:
            year, n, area = row["ano"], row["questao"], row["area"]
            key = f"{year}-{n}"
            group = [r for r in items[year] if r["CO_PROVA"] == row["prova"] and r["SG_AREA"] == area
                     and r["TX_COR"].upper() == "AZUL" and r["IN_ITEM_ABAN"] == "0"
                     and r["NU_PARAM_B"] and r["TX_GABARITO"] in list("ABCDE")]
            matched = [r for r in group if r["CO_ITEM"] == row["item"] and position(r, year) == int(n)]
            require(len(matched) == 1, f"Item ou posição ambíguos: {key}")
            r = matched[0]
            lo, hi = statistics.quantiles([float(v["NU_PARAM_B"]) for v in group], n=3, method="inclusive")
            b = float(r["NU_PARAM_B"])
            level = "easy" if b <= lo else "medium" if b <= hi else "hard"
            prefix = f"enem-api-{REV}/public/{year}/questions/{n}/"
            raw = z.read(prefix + "details.json")
            digest = hashlib.sha256(raw)
            q = json.loads(raw)
            options = q["alternatives"]
            require([o["letter"] for o in options] == list("ABCDE") and all(o["text"] and not o["file"] for o in options), key)
            answer = row["gabarito"]
            require(q["index"] == int(n) and q["year"] == int(year) and
                    q["correctAlternative"] == answer == r["TX_GABARITO"] and
                    [o["letter"] for o in options if o["isCorrect"]] == [answer], f"Gabarito divergente: {key}")
            fields = [plain(q["context"]) + "\n\n" + plain(q["alternativesIntroduction"])] + [plain(o["text"]) for o in options]
            fields = [corrected(text, changes.get(key, {}).get(str(i), [])) for i, text in enumerate(fields)]
            ident = f"enem-{year}-{row['item']}"
            file_id = ""
            alt = row["descricao_imagem"]
            require(len(q["files"]) == int(bool(alt)), f"Figura ou descrição ausente: {key}")
            if alt:
                name = q["files"][0].rsplit("/", 1)[1]
                image = z.read(prefix + name)
                digest.update(image)
                require(image.startswith(b"\x89PNG\r\n\x1a\n"), f"PNG inválido: {key}")
                file_id = ident + "-fig"
                images.append(dict(id=file_id, question_id=ident, size=len(image), sha256=hashlib.sha256(image).hexdigest(),
                                   content=base64.b64encode(image).decode("ascii")))
            require(digest.hexdigest() == row["sha256_origem"], f"Transcrição ou imagem divergente: {key}")
            require(all(v.strip() for v in [*fields, row["materia"], row["tema"], row["resolucao"]]), key)
            batch.append(dict(id=ident, year=year, area=area, booklet=row["prova"], position=n, page=row["pagina"],
                              b=r["NU_PARAM_B"], cut1=lo, cut2=hi, subject=row["materia"], topic=row["tema"],
                              difficulty=level, statement=fields[0], options=json.dumps(fields[1:], ensure_ascii=False),
                              correct_option=ord(answer)-ord("A"), explanation=row["resolucao"], image_file_id=file_id, image_alt=alt))
    groups = Counter((v["year"], v["area"], v["difficulty"]) for v in batch)
    require(groups == Counter({(str(y), a, d): 2 for y in range(2017, 2022) for a in AREAS for d in LEVELS}), "Cobertura do lote")
    require(len({x["id"] for x in batch}) == 120 and len(images) == 26, "IDs ou número de figuras")
    for name, rows in [("questoes.csv", batch), ("imagens.csv", images)]:
        write_csv(output / name, list(rows[0]), rows)
    print(f"{len(batch)} questões e {len(images)} figuras verificadas")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--cache", type=Path, required=True, help="pasta de downloads reutilizáveis")
    parser.add_argument("--output", type=Path, default=HERE)
    args = parser.parse_args()
    build(args.cache, args.output)
