"""Ponte local opcional do Nilo. Execute no diretório da instância de teste."""
import argparse
import ctypes
import json
import os
from pathlib import Path
import re
import select
import signal
import shutil
import socket
import struct
import subprocess
import sys
import tempfile
import time

ACTIONS = ("SEGUIR", "ESPERAR", "DEFESA", "KIT_MADEIRA", "NADA")
GOALS = {
    "VIAGEM": "Quero que você me acompanhe na viagem.",
    "PAUSA": "Fique onde está enquanto organizo a base.",
    "PERIGO": "Preciso ativar a proteção contra monstros próximos.",
    "INICIO": "Quero um kit básico de ferramentas de madeira.",
    "AVENTURA": "Escolha a próxima preparação para uma aventura. Priorize ferramentas, depois defesa e companhia.",
}
SCHEMA = {"type": "object", "properties": {"action": {"type": "string", "enum": ACTIONS}},
          "required": ["action"], "additionalProperties": False}


def restrict_execution(agy):
    """Landlock é herdado pelos filhos. Falha fechada em kernel sem suporte."""
    if sys.platform != "linux" or os.uname().machine != "x86_64":
        raise RuntimeError("Requer Linux x86_64 com Landlock")
    libc = ctypes.CDLL(None, use_errno=True)

    def check(result):
        if result < 0:
            raise OSError(ctypes.get_errno(), "Landlock indisponível")
        return result

    # ABI x86_64 de linux/landlock.h. Somente EXECUTE no binário e seu intérprete ELF.
    execute = ctypes.c_uint64(1)
    rules = check(libc.syscall(444, ctypes.byref(execute), 8, 0))
    try:
        for path in (agy, "/lib64/ld-linux-x86-64.so.2"):
            fd = os.open(path, os.O_PATH)
            try:
                check(libc.syscall(445, rules, 1, struct.pack("=Qi", 1, fd), 0))
            finally:
                os.close(fd)
        check(libc.prctl(38, 1, 0, 0, 0))  # PR_SET_NO_NEW_PRIVS
        check(libc.syscall(446, rules, 0))
    finally:
        os.close(rules)


def prompt(data, model):
    fields = data.decode("ascii").split(" ")
    if len(fields) != 5 or fields[0] != model or fields[1] not in GOALS:
        raise ValueError("Pedido ou modelo inválido")
    if any(flag not in ("true", "false") for flag in fields[2:]):
        raise ValueError("Estado inválido")
    return ("Escolha uma ação do Nilo no Minecraft. Não use ferramentas nem comandos. "
            "Retorne exatamente um objeto JSON em uma linha, por exemplo {\"action\":\"SEGUIR\"}. DEFESA ativa a proteção. KIT_MADEIRA "
            "pede o kit básico. NADA se não houver ação necessária. "
            f"Objetivo: {GOALS[fields[1]]} Seguindo: {fields[2]}. Defesa: {fields[3]}. "
            f"Picareta na mochila: {fields[4]}.")


def unique(pairs):
    result = dict(pairs)
    if len(result) != len(pairs):
        raise ValueError("Chave repetida")
    return result


def parse(output, free=None):
    result = None
    for line in output.splitlines():
        event = json.loads(line, object_pairs_hook=unique)
        if result is not None or not isinstance(event, dict):
            raise ValueError("Evento fora da sequência")
        kind = event.get("event")
        if kind == "init":
            continue
        if kind == "step_update" and event["step_update"]["step_type"] in (
                "user_input", "agent_response", "finish"):
            continue
        if kind != "result":
            raise ValueError("Ferramenta ou evento inesperado")
        result = event["result"]
    if not isinstance(result, dict) or result.get("status") != "SUCCESS":
        raise ValueError("Sem decisão")
    choice = result["structured_output"]
    if free is None and (not isinstance(choice, dict) or set(choice) != {"action"} or choice["action"] not in ACTIONS):
        raise ValueError("Ação inválida")
    # A CLI pode concatenar as respostas das tentativas de validar o esquema.
    # Aceitar somente repetições idênticas da mesma ação, sem texto livre.
    replies = result["response"].splitlines()
    if not replies or any(json.loads(line, object_pairs_hook=unique) != choice for line in replies):
        raise ValueError("Respostas divergentes")
    tokens = result.get("usage", {}).get("total_tokens")
    return (choice["action"] if free is None else free.validate(choice)), tokens if type(tokens) is int else None


def collect(process, peer, limit=48, free=None):
    deadline = time.monotonic() + limit
    output = bytearray()
    while True:
        remaining = deadline - time.monotonic()
        if remaining <= 0:
            raise TimeoutError("Prazo excedido")
        ready = select.select([peer, process.stdout], [], [], remaining)[0]
        if peer in ready:
            raise ConnectionAbortedError("Cancelamento ou dados extras")
        if process.stdout in ready:
            chunk = os.read(process.stdout.fileno(), 8192)
            if not chunk:
                if process.wait(timeout=max(0.01, deadline - time.monotonic())):
                    raise ValueError("Falha da CLI")
                return parse(output, free)
            output.extend(chunk)
            if len(output) > 131072:
                raise ValueError("Resposta muito grande")


def decide(agy, model, question, peer, free=None):
    args = [agy, "--no-server", "--sandbox", "--disable-slash-commands", "--model", model,
            "--output-format", "stream-json", "--print-timeout", "40s",
            "--json-schema", json.dumps(SCHEMA if free is None else free.SCHEMA), "--print", question]
    with tempfile.TemporaryDirectory(prefix="nilo-ia-") as folder:
        env = {k: v for k, v in os.environ.items() if k in (
            "HOME", "USER", "LANG", "PATH", "XDG_CONFIG_HOME", "XDG_RUNTIME_DIR", "DBUS_SESSION_BUS_ADDRESS")}
        env["PWD"] = folder
        with subprocess.Popen(args, cwd=folder, env=env, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE,
                              stderr=subprocess.DEVNULL, start_new_session=True) as process:
            try:
                return collect(process, peer, free=free)
            finally:
                if process.poll() is None:
                    try:
                        os.killpg(process.pid, signal.SIGKILL)
                    except ProcessLookupError:
                        pass
                    process.wait()


def same_user(peer):
    _, uid, _ = struct.unpack("3i", peer.getsockopt(socket.SOL_SOCKET, socket.SO_PEERCRED, 12))
    return uid == os.getuid()


def serve(model, count, autonomous=False):
    free = None
    history = []
    session = None
    if autonomous:
        if __package__:
            from . import livre as free
        else:
            import livre as free
    if not re.fullmatch("[a-z][a-z0-9-]{0,63}", model):
        raise ValueError("Modelo inválido")
    agy = shutil.which("agy")
    if not agy or not Path(agy).is_absolute():
        raise RuntimeError("Instale a CLI agy antes de iniciar")
    restrict_execution(agy)
    os.umask(0o077)
    path = Path("config/nilo-livre.sock" if autonomous else "config/nilo-ia.sock")
    if path.parent.is_symlink() or path.parent.stat().st_uid != os.getuid() or path.parent.stat().st_mode & 0o022:
        raise PermissionError("config precisa pertencer ao usuário e impedir escrita por terceiros")
    with socket.socket(socket.AF_UNIX) as listener:
        listener.bind(str(path))
        inode = path.lstat().st_ino
        try:
            listener.listen(1)
            listener.settimeout(300)
            print(f"Pronto para {count} consulta(s) com {model}.", flush=True)
            for turn in range(count):
                peer, _ = listener.accept()
                with peer:
                    peer.settimeout(2)
                    try:
                        if not same_user(peer):
                            continue
                        with peer.makefile("rb", buffering=0) as stream:
                            size = 8193 if autonomous else 128
                            data = stream.readline(size + 1)
                        if not data.endswith(b"\n") or len(data) > size:
                            continue
                        start = time.monotonic()
                        if autonomous:
                            question = free.prompt(data[:-1], model, history[-5:], turn + 1 == count)
                            current = data.split(b" ")[2]
                            if session is None:
                                session = current
                                diary = Path("config") / ("diario-nilo-" + os.urandom(8).hex() + ".txt")
                                diary.touch(mode=0o600, exist_ok=False)
                                print(f"Diário em {diary}", flush=True)
                            if session != current:
                                break
                            (wire, note), tokens = decide(agy, model, question, peer, free)
                            if turn + 1 == count and wire.split(b"\n")[0] != b"FIM":
                                wire = b"FIM"
                            with open(os.open(diary, os.O_WRONLY | os.O_APPEND | os.O_NOFOLLOW),
                                      "a", encoding="utf-8") as out:
                                if os.fstat(out.fileno()).st_size + len(note.encode()) + 2 > 32768:
                                    break
                                out.write(note + "\n\n")
                            action = wire.split(b"\n")[0].decode("ascii")
                            history.append(note + " Plano pedido: " + action)
                        else:
                            action, tokens = decide(agy, model, prompt(data[:-1], model), peer)
                            wire = action.encode("ascii")
                        peer.sendall(bytes([len(wire)]) + wire)
                        print(f"{action} em {time.monotonic()-start:.1f} s, tokens {tokens}", flush=True)
                        if autonomous and "FIM" in action.split("|"):
                            break
                    except (OSError, ValueError, KeyError, TypeError, AttributeError, subprocess.SubprocessError) as exc:
                        print(f"Sem ação ({type(exc).__name__}). Confira acesso, formato ou cancelamento.", flush=True)
                        if autonomous:
                            break
        finally:
            if path.is_socket() and path.lstat().st_ino == inode:
                path.unlink(missing_ok=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--modelo", default="gemini-helium-low")
    parser.add_argument("--pedidos", type=int, choices=range(1, 11), default=1)
    parser.add_argument("--livre", action="store_true")
    args = parser.parse_args()
    serve(args.modelo, args.pedidos, args.livre)
