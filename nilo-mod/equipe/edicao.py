"""Edições em cópias mínimas e validação conjunta fora da árvore principal."""
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile

INSTRUCAO = """Edite os arquivos indicados no diretório atual usando somente ferramentas de leitura e
edição de arquivos. Não rode comandos, não acesse a rede, não saia desta pasta e não faça commits.
O coordenador rodará os testes. Resuma as mudanças e limitações em português em até 150 palavras.
"""


def plano(pasta):
    config = json.loads((pasta / "arquivos.json").read_text())
    donos = set()
    if not config or set(config) - {"opencode", "antigravity"}:
        raise ValueError("Indique ao menos um agente conhecido.")
    for nome, item in config.items():
        edita, le = item["editar"], item["ler"]
        if not isinstance(edita, list) or not isinstance(le, list) or not edita:
            raise ValueError("Defina listas de edição e leitura para cada agente.")
        for arq in edita + le:
            if not re.fullmatch(r"src/(?:[A-Za-z0-9_-]+/)+[A-Za-z0-9_.-]+\.(?:java|json)", arq):
                raise ValueError(f"Arquivo inválido: {arq}")
        if donos.intersection(edita) or len(set(edita + le)) != len(edita + le):
            raise ValueError("Há arquivos repetidos ou dois responsáveis pela mesma edição.")
        donos.update(edita)
    return config


def pedido(texto, item):
    return (INSTRUCAO + "Pode editar: " + ", ".join(item["editar"]) +
            "\nSomente leitura: " + ", ".join(item["ler"]) + "\n" + texto)


def materializar(root, base, item, destino):
    originais = {}
    for arq in item["ler"] + item["editar"]:
        dados = subprocess.check_output(["git", "show", base + ":./" + arq], cwd=root)
        dados.decode("utf-8")
        arquivo = destino / arq
        arquivo.parent.mkdir(parents=True, exist_ok=True)
        arquivo.write_bytes(dados)
        originais[arq] = dados
    return originais


def diferenca(destino, originais, item):
    arquivos = set()
    for caminho in destino.rglob("*"):
        if caminho.is_symlink() or not (caminho.is_file() or caminho.is_dir()):
            raise ValueError("Link ou arquivo especial na entrega.")
        if caminho.is_file():
            arquivos.add(str(caminho.relative_to(destino)))
    if arquivos != set(originais):
        raise ValueError("Arquivo adicionado ou removido fora do contrato.")
    partes = []
    for arq, anterior in originais.items():
        caminho = destino / arq
        if caminho.stat().st_size > 512_000:
            raise ValueError("Arquivo grande demais.")
        atual = caminho.read_bytes()
        if atual == anterior:
            continue
        if arq not in item["editar"] or b"\0" in atual or not atual.strip():
            raise ValueError(f"Alteração inválida: {arq}")
        atual.decode("utf-8")
        proc = subprocess.run(["diff", "-u", "--label", "a/" + arq, "--label", "b/" + arq,
                               "-", str(caminho)], input=anterior, stdout=subprocess.PIPE)
        if proc.returncode != 1:
            raise ValueError("Não foi possível gerar o patch.")
        partes.append(proc.stdout)
    if not partes:
        raise ValueError("Nenhuma alteração entregue.")
    return b"".join(partes)


def editar(consultar, args, segundos, pasta, root, base, item):
    with tempfile.TemporaryDirectory(prefix="nilo-edicao-") as tmp:
        destino = Path(tmp)
        originais = materializar(root, base, item, destino)
        env = os.environ.copy()
        if args[0] == "opencode":
            env["OPENCODE_CONFIG_CONTENT"] = json.dumps({"permission": {
                "*": "deny", "read": "allow", "glob": "allow", "grep": "allow",
                "edit": "allow", "external_directory": "deny", "bash": "deny"}})
        codigo = consultar(args, segundos, pasta, destino, env)
        if codigo == 0:
            patch = diferenca(destino, originais, item)
            (pasta / "codigo.patch").write_bytes(patch)
        return codigo


def validar(root, quadro, nomes, base, testar):
    with tempfile.TemporaryDirectory(prefix="nilo-revisao-") as tmp:
        def rodar(*args, **kw):
            return subprocess.run(args, cwd=tmp, check=True, **kw)
        repo = Path(subprocess.check_output(["git", "rev-parse", "--show-toplevel"], cwd=root, text=True).strip())
        modulo = root.relative_to(repo)
        rodar("git", "clone", "-q", "--no-local", "--no-checkout", str(repo), ".")
        rodar("git", "checkout", "-q", "--detach", base)
        hashes = {}
        for nome in nomes:
            patch = (quadro / nome / "codigo.patch").read_bytes()
            hashes[nome] = hashlib.sha256(patch).hexdigest()
            meta = json.loads((quadro / nome / "estado.json").read_text())
            if meta["patch"] != hashes[nome]:
                raise ValueError(f"Patch de {nome} alterado após a entrega.")
            prefixo = [] if modulo == Path(".") else ["--directory=" + str(modulo)]
            rodar("git", "apply", "--index", "--whitespace=error", *prefixo, "-", input=patch)
        rodar("git", "diff", "--cached", "--check")
        rodar("git", "--no-pager", "diff", "--cached", "--stat" if testar else "--patch")
        if testar:
            motor = Path(tmp) / "playerengine"
            if modulo == Path("nilo-mod") and motor.is_dir():
                subprocess.run(["./gradlew", ":fabric:remapJar"], cwd=motor, check=True, timeout=1200)
            subprocess.run(["./nilo", "testar"], cwd=Path(tmp) / modulo, check=True, timeout=1200)
            return json.dumps(dict(base=base, patches=hashes, testes="passaram"), indent=2)
