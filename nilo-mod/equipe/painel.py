"""Quadro local para o Codex coordenar duas consultas independentes."""
import argparse
import concurrent.futures
import datetime
import fcntl
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import signal
import subprocess
import tempfile
import time

if __package__:
    from . import edicao
else:
    import edicao

BASE = Path(__file__).resolve().parent
ROOT = BASE.parent
LOCAL = ROOT / "equipe-local"
AGENTES = ("opencode", "antigravity")
INSTRUCAO = ("Responda em português em até 220 palavras. Trabalhe só com este enunciado. "
             "Não leia arquivos, não use ferramentas nem rede e não altere nada.\n\n")


def git(*args, cwd=ROOT):
    return subprocess.check_output(["git", *args], cwd=cwd, text=True).strip()


def gravar(path, texto):
    with tempfile.NamedTemporaryFile("w", dir=path.parent, delete=False, encoding="utf-8") as tmp:
        tmp.write(texto)
    os.replace(tmp.name, path)


def preparar():
    if git("branch", "--show-current") != "main":
        raise ValueError("Execute preparar na pasta principal, branch main.")
    LOCAL.mkdir(exist_ok=True)
    for nome in AGENTES:
        path, branch = LOCAL / nome, "equipe/" + nome
        if path.exists():
            if not (path / ".git").is_file() or git("branch", "--show-current", cwd=path) != branch:
                raise ValueError(f"Pasta existente divergente. Confira {path}")
        else:
            args = [str(path), branch] if git("branch", "--list", branch) else ["-b", branch, str(path), "HEAD"]
            git("worktree", "add", *args)
        print(nome, git("rev-parse", "--short", "HEAD", cwd=path), path)
    (LOCAL / "quadro").mkdir(exist_ok=True)


def ler_tarefa(rodada, nome):
    pasta = BASE / "rodadas" / rodada
    config = json.loads((pasta / "modelos.json").read_text())
    modelo = config[nome]
    segundos = config["segundos"]
    if not isinstance(segundos, int) or not 5 <= segundos <= 600:
        raise ValueError("Use de 5 a 600 segundos por consulta.")
    if not re.fullmatch(r"[a-zA-Z0-9][a-zA-Z0-9_./:-]{0,100}", modelo):
        raise ValueError("Identificador de modelo inválido.")
    if nome == "opencode" and modelo != "opencode/deepseek-v4.1-flash-free":
        raise ValueError("A rota econômica aceita apenas o DeepSeek gratuito configurado.")
    arquivo = pasta / (nome + ".md")
    if arquivo.is_symlink() or not arquivo.resolve().is_relative_to((BASE / "rodadas").resolve()):
        raise ValueError("O pedido deve ser um arquivo local da rodada.")
    texto = arquivo.read_text().strip()
    if not 1 <= len(texto) <= 4000:
        raise ValueError("Forneça uma tarefa de 1 a 4.000 caracteres.")
    # Cada rodada preserva o contexto que entrou no hash da proposta.
    direcao = pasta / "direcao.md"
    if direcao.is_symlink():
        raise ValueError("Direção de rodada inválida.")
    if direcao.is_file():
        resumo = direcao.read_text(encoding="utf-8").strip()
        if not 1 <= len(resumo) <= 1200:
            raise ValueError("O resumo de direção deve ter até 1.200 caracteres.")
        texto = resumo + "\n\nPedido da rodada\n" + texto
    return modelo, segundos, INSTRUCAO + texto


def comando(nome, modelo, prompt, segundos, editar=False):
    if nome == "opencode":
        return ["opencode", "run", "--standalone", "--agent", "build" if editar else "plan", "--model", modelo, prompt]
    return ["agy", "--no-server", "--sandbox", "--mode", "accept-edits" if editar else "plan", "--disable-slash-commands",
            "--model", modelo, "--print-timeout", f"{segundos}s", "--print", prompt]


def consultar(args, limite, pasta, destino=None, env=None):
    # Algumas CLIs consultam PWD mesmo com cwd definido. A cópia original fica
    # oculta no namespace do editor, inclusive se ele tentar abrir um caminho absoluto.
    with tempfile.TemporaryDirectory(prefix="nilo-") as cwd, \
            (pasta / "saida.txt").open("w") as out, (pasta / "diagnostico.txt").open("w") as err:
        local = Path(destino or cwd).resolve()
        env = dict(os.environ if env is None else env, PWD=str(local))
        for chave in ("OLDPWD", "INIT_CWD", "GIT_DIR", "GIT_WORK_TREE"):
            env.pop(chave, None)
        projeto = Path(git("rev-parse", "--show-toplevel"))
        if local.is_relative_to(projeto):
            raise ValueError("Escolha uma pasta temporária fora do projeto.")
        if not shutil.which("bwrap"):
            raise ValueError("Instale Bubblewrap para ocultar o projeto dos editores.")
        isolado = ["bwrap", "--die-with-parent", "--unshare-pid", "--bind", "/", "/",
                   "--dev", "/dev", "--proc", "/proc", "--tmpfs", str(projeto), "--remount-ro", str(projeto),
                   "--chdir", str(local), "--", *args]
        proc = subprocess.Popen(isolado, cwd=local, env=env, stdin=subprocess.DEVNULL, stdout=out,
                                stderr=err, start_new_session=True)
        try:
            return proc.wait(timeout=limite)
        finally:
            if proc.poll() is None:
                os.killpg(proc.pid, signal.SIGTERM)
                try:
                    proc.wait(timeout=3)
                except subprocess.TimeoutExpired:
                    os.killpg(proc.pid, signal.SIGKILL)
                    proc.wait()


def mudou(meta, dados):
    modelo, segundos, prompt = dados
    return (meta["modelo"] != modelo or meta["limite"] != segundos
            or meta["pedido"] != hashlib.sha256(prompt.encode()).hexdigest())


def nova(rodada):
    pasta = BASE / "rodadas" / rodada
    pasta.mkdir()
    shutil.copyfile(BASE / "padrao.json", pasta / "modelos.json")
    shutil.copyfile(BASE / "direcao.md", pasta / "direcao.md")
    for nome in (*AGENTES, "codex"):
        (pasta / (nome + ".md")).touch()
    print("Preencha os pedidos em", pasta)


def executar(rodada, nome, dados, item=None, base=None):
    modelo, segundos, prompt = dados
    pasta = LOCAL / "quadro" / rodada / nome
    pasta.mkdir(parents=True, exist_ok=True)
    with (pasta / "trava").open("a") as lock:
        try:
            fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            print(nome, "já está em execução.")
            return False
        estado = pasta / "estado.json"
        if estado.exists():
            anterior = json.loads(estado.read_text())
            if mudou(anterior, dados):
                print(nome, "pedido ou configuração alterados. Crie outra rodada. Nenhum envio.")
                return False
            print(nome, "já registrado. Nenhum novo envio.")
            return anterior["estado"] == "revisar"
        args = comando(nome, modelo, prompt, segundos, bool(item))
        if not shutil.which(args[0]):
            print(nome, "CLI indisponível.")
            return False
        inicio = time.monotonic()
        meta = dict(agente=nome, modelo=modelo, limite=segundos, base=base or git("rev-parse", "HEAD"),
                    pedido=hashlib.sha256(prompt.encode()).hexdigest(), estado="executando",
                    inicio=datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"))
        gravar(estado, json.dumps(meta, indent=2) + "\n")
        try:
            if item:
                codigo = edicao.editar(consultar, args, segundos, pasta, ROOT, meta["base"], item)
            else:
                codigo = consultar(args, segundos, pasta)
            meta["codigo"] = codigo
            resposta = (pasta / "saida.txt").read_text(errors="replace").strip()
            falhou = re.search(r"(?im)^\s*(error:|erro:|quota exceeded|rate limit exceeded|authentication failed)", resposta)
            if codigo == 0 and (resposta or item) and not falhou:
                gravar(pasta / "proposta.md", resposta + "\n")
                if item:
                    meta["patch"] = hashlib.sha256((pasta / "codigo.patch").read_bytes()).hexdigest()
                meta["estado"] = "revisar"
            else:
                meta["estado"] = "falha"
        except subprocess.TimeoutExpired:
            meta["estado"] = "tempo esgotado"
        except (OSError, ValueError, subprocess.CalledProcessError) as exc:
            print(nome, exc)
            meta.update(estado="falha", erro=str(exc))
        finally:
            meta["duracao"] = round(time.monotonic() - inicio, 1)
            gravar(estado, json.dumps(meta, indent=2) + "\n")
        print(nome, modelo, meta["estado"], meta["duracao"], "s", flush=True)
        return meta["estado"] == "revisar"


def tarefa(rodada, nome, item):
    modelo, segundos, prompt = ler_tarefa(rodada, nome)
    if item:
        prompt = edicao.pedido(prompt.removeprefix(INSTRUCAO), item)
    return modelo, segundos, prompt


def conclusao(rodada):
    # O resultado versionado acompanha até uma cópia sem o quadro local.
    for relatorio in (BASE / "rodadas" / rodada / "resultado.md",
                      LOCAL / "quadro" / rodada / "decisao.md"):
        if relatorio.is_file() and relatorio.read_text(encoding="utf-8").strip():
            return relatorio
    return None


def mostrar(rodada):
    pasta_rodada = BASE / "rodadas" / rodada
    plano = edicao.plano(pasta_rodada) if (pasta_rodada / "arquivos.json").exists() else {}
    quadro = LOCAL / "quadro" / rodada
    resultado = conclusao(rodada)
    print(f"Rodada {rodada}   •   {resultado or quadro}")
    if resultado and not any((quadro / nome / "estado.json").exists() for nome in AGENTES):
        print("Codex rodada encerrada • consulte o resultado antes de continuar")
        return
    for nome in AGENTES:
        if plano and nome not in plano:
            continue
        pasta = quadro / nome
        estado = pasta / "estado.json"
        if not estado.exists():
            print(nome, "sem registro local" if resultado else "pendente")
            continue
        m = json.loads(estado.read_text())
        situacao = m["estado"]
        if situacao == "executando":
            with (pasta / "trava").open("a") as lock:
                try:
                    fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
                    situacao = "interrompido"
                except BlockingIOError:
                    pass
        if mudou(m, tarefa(rodada, nome, plano.get(nome))):
            situacao += " (pedido alterado)"
        if situacao == "revisar" and resultado:
            situacao = "revisado"
        print(nome, m["modelo"], situacao, f"{m.get('duracao','–')}s", "base", m["base"][:8])
    print("Codex", "rodada encerrada" if resultado else "aguardando revisão")


def main():
    os.umask(0o077)
    p = argparse.ArgumentParser(description=__doc__)
    p.add_argument("acao", choices=["preparar", "status", "rodar", "nova", "editar", "revisar", "testar"], nargs="?", default="status")
    p.add_argument("rodada", nargs="?")
    p.add_argument("agente", choices=AGENTES + ("ambos",), default="ambos", nargs="?")
    op = p.parse_args()
    raiz_git = ROOT if (ROOT / ".git").exists() else ROOT.parent
    if (raiz_git / ".git").is_file():
        p.error("Abra o painel na pasta principal do Nilo para usar o quadro compartilhado.")
    if op.acao == "preparar":
        preparar()
        return 0
    if not op.rodada:
        if op.acao != "status":
            p.error("Indique a rodada.")
        for pasta in sorted((BASE / "rodadas").iterdir()):
            if pasta.is_dir():
                mostrar(pasta.name)
        return 0
    rodada = op.rodada
    if not re.fullmatch(r"[a-zA-Z0-9_-]{1,48}", rodada):
        p.error("Nome de rodada inválido.")
    if op.acao == "nova":
        nova(rodada)
        return 0
    if not (BASE / "rodadas" / rodada).is_dir():
        p.error("Rodada inexistente.")
    if op.acao == "status":
        mostrar(rodada)
        return 0
    if op.acao in ("rodar", "editar") and (resultado := conclusao(rodada)):
        p.error(f"Rodada encerrada. Nenhum envio. Consulte {resultado} ou crie outra rodada.")
    nomes = AGENTES if op.agente == "ambos" else (op.agente,)
    pasta = BASE / "rodadas" / rodada
    plano = edicao.plano(pasta) if (pasta / "arquivos.json").exists() else {}
    if bool(plano) != (op.acao != "rodar"):
        p.error("Use editar para rodadas com arquivos.json e rodar para consultas.")
    if plano and op.agente == "ambos":
        nomes = tuple(n for n in AGENTES if n in plano)
    if plano and any(n not in plano for n in nomes):
        p.error("Agente sem tarefa nesta rodada.")
    pedidos = {n: tarefa(rodada, n, plano.get(n)) for n in nomes}
    base = git("rev-parse", "HEAD")
    quadro = LOCAL / "quadro" / rodada
    if plano:
        if git("branch", "--show-current") != "main" or git("status", "--porcelain", "--", "src"):
            p.error("Use main com src limpo para editar ou validar.")
        for nome in nomes:
            for arq in plano[nome]["editar"] + plano[nome]["ler"]:
                git("cat-file", "-e", base + ":./" + arq)
            estado = quadro / nome / "estado.json"
            if estado.exists() or op.acao != "editar":
                meta = json.loads(estado.read_text())
                if meta["base"] != base or mudou(meta, pedidos[nome]) or meta["estado"] != "revisar":
                    p.error(f"Entrega de {nome} indisponível ou desatualizada.")
        if op.acao != "editar":
            resultado = edicao.validar(ROOT, quadro, nomes, base, op.acao == "testar")
            if resultado:
                gravar(quadro / ("testes-" + op.agente + ".json"), resultado)
            return 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
        tarefas = [pool.submit(executar, rodada, n, dados, plano.get(n), base) for n, dados in pedidos.items()]
        resultados = [t.result() for t in tarefas]
    return 0 if all(resultados) else 1


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, KeyError, TypeError, subprocess.SubprocessError) as exc:
        raise SystemExit(f"Painel do Nilo • {exc}")
