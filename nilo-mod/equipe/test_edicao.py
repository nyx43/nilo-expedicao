import json
import os
from pathlib import Path
import subprocess
import shutil
import tempfile
import unittest
from equipe import painel as p
from equipe import edicao


class Edicao(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.root = Path(tmp.name)

    def test_escopo(self):
        arquivo = self.root / "A.java"
        arquivo.write_text("novo")
        with self.assertRaises(ValueError):
            edicao.diferenca(self.root, {"A.java": b"antigo"}, {"editar": []})
        with self.assertRaises(ValueError):
            edicao.diferenca(self.root, {}, {"editar": []})
        arquivo.unlink()
        arquivo.symlink_to("B.java")
        with self.assertRaises(ValueError):
            edicao.diferenca(self.root, {"A.java": b"antigo"}, {"editar": ["A.java"]})

    def test_conflito(self):
        for nome in ("src/test/A.java", "src/../A.java"):
            config = {a: dict(editar=[nome], ler=[]) for a in p.AGENTES}
            (self.root / "arquivos.json").write_text(json.dumps(config))
            with self.assertRaises(ValueError):
                edicao.plano(self.root)

    def test_duas_entregas(self):
        # Cada ferramenta simulada precisa encontrar a outra em execução.
        repo = self.root / "repo"
        origem = Path(p.git("rev-parse", "--show-toplevel"))
        subprocess.run(["git", "clone", "-q", "-b", "main", str(origem), repo], check=True)
        repo = repo / p.ROOT.relative_to(origem)
        shutil.copyfile(p.BASE / "direcao.md", repo / "equipe/direcao.md")
        for arquivo in p.BASE.glob("*.py"):
            shutil.copyfile(arquivo, repo / "equipe" / arquivo.name)
        rodadas = repo / "equipe" / "rodadas"
        shutil.copytree(rodadas / "02", rodadas / "simulada",
                        ignore=shutil.ignore_patterns("resultado.md"))
        shutil.copyfile(p.BASE / "direcao.md", rodadas / "simulada/direcao.md")
        for nome in ("opencode", "agy"):
            cli = self.root / nome
            cli.write_text("""#!/usr/bin/env python3
from pathlib import Path
import os, sys, time
cli = Path(sys.argv[0])
opencode = cli.name == 'opencode'
assert ('build' if opencode else 'accept-edits') in sys.argv
assert Path(os.environ['PWD']) == Path.cwd()
with open(os.devnull, 'wb') as test:
    test.write(b'child-process')
assert 'OLDPWD' not in os.environ
assert not (cli.parent / 'repo' / 'nilo').exists()
assert not (cli.parent / 'repo' / 'nilo-mod' / 'nilo').exists()
assert 'modpacks' in sys.argv[-1]
assert not Path('.git').exists()
assert len(list(Path('src').rglob('*.java'))) == 2
cli.with_suffix('.pronto').touch()
for _ in range(100):
    if len(list(cli.parent.glob('*.pronto'))) == 2:
        break
    time.sleep(.03)
else:
    sys.exit(1)
arquivo = next(Path('src').rglob('NiloConfigTest.java' if opencode else 'NiloConfig.java'))
with arquivo.open('a') as saida:
    saida.write('// Simulação local.\\n')
print('ok')
""")
            cli.chmod(0o700)
        def painel(acao, espera=0, rodada="simulada"):
            env = dict(os.environ, PATH=str(self.root) + os.pathsep + os.environ["PATH"])
            res = subprocess.run(["./nilo", "equipe", acao, rodada], env=env, cwd=repo,
                                 stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True)
            self.assertEqual(res.returncode, espera, res.stdout[-1600:])
            return res.stdout
        self.assertIn("rodada encerrada", painel("status", rodada="02"))
        self.assertIn("Nenhum envio", painel("editar", 2, "02"))
        self.assertIn("Nenhum envio", painel("rodar", 2, "01"))
        self.assertFalse(list(self.root.glob("*.pronto")))
        self.assertFalse((repo / "equipe-local").exists())
        painel("rodar", 2)
        painel("editar")
        self.assertEqual(painel("revisar").count("+// Simulação local."), 2)
        self.assertEqual(p.git("status", "--porcelain", "--", "src", cwd=repo), "")
        if os.getenv("NILO_TESTAR_JOGO") == "1":
            print(painel("testar")[-700:])
        entrega = repo / "equipe-local/quadro/simulada/opencode/codigo.patch"
        entrega.write_bytes(b"alterado")
        self.assertIn("alterado", painel("revisar", 1))
