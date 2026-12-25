import contextlib
import fcntl
import io
import subprocess
import tempfile
import unittest
from pathlib import Path
from unittest.mock import patch
from equipe import painel as p


class Painel(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        local = Path(temp.name)
        (local / "rodadas").mkdir()
        (local / "direcao.md").write_text("Contexto inicial")
        (local / "padrao.json").write_bytes((p.BASE / "padrao.json").read_bytes())
        for nome, valor in (("LOCAL", local), ("BASE", local), ("git", lambda *a: "abc"),
                            ("shutil.which", lambda cmd: cmd)):
            alvo = patch("equipe.painel." + nome, valor)
            alvo.start()
            self.addCleanup(alvo.stop)
        p.nova("02")
        self.arquivo = local / "rodadas/02/antigravity.md"
        self.arquivo.write_text("Analisar")
        self.dados = p.ler_tarefa("02", "antigravity")
        self.pasta = local / "quadro/02/antigravity"

    def test_nova(self):
        self.assertEqual(self.dados[0], "gemini-4-neon-low")
        with self.assertRaises(FileExistsError):
            p.nova("02")
        with self.assertRaises(ValueError):
            p.ler_tarefa("02", "opencode")

    def test_direcao_congelada_em_consulta_e_edicao(self):
        (p.BASE / "direcao.md").write_text("Próxima versão")
        for item in (None, {"editar": ["src/test/Exemplo.java"], "ler": []}):
            prompt = p.tarefa("02", "antigravity", item)[2]
            self.assertIn("Contexto inicial", prompt)
            self.assertIn("Analisar", prompt)
            self.assertNotIn("Próxima versão", prompt)
        self.arquivo.parent.joinpath("direcao.md").unlink()
        self.assertEqual(p.ler_tarefa("02", "antigravity")[2], p.INSTRUCAO + "Analisar")

    def test_repeticao(self):
        def responder(args, segundos, pasta):
            (pasta / "saida.txt").write_text("Proposta")
            return 0
        with patch.object(p, "consultar", side_effect=responder) as cli:
            for _ in range(2):
                self.assertTrue(p.executar("02", "antigravity", self.dados))
            self.arquivo.write_text("Outra")
            self.assertFalse(p.executar("02", "antigravity", p.ler_tarefa("02", "antigravity")))
            cli.assert_called_once()

    def test_quadro_local_revisado_nao_repete_consulta(self):
        decisao = self.pasta.parent / "decisao.md"
        decisao.parent.mkdir(parents=True)
        decisao.write_text("   \n")
        self.assertIsNone(p.conclusao("02"))
        decisao.write_text("Integrada com ajustes.")
        self.assertEqual(p.conclusao("02"), decisao)
        erro = io.StringIO()
        with patch("sys.argv", ["painel", "rodar", "02", "antigravity"]), \
                patch.object(p, "consultar") as cli, contextlib.redirect_stderr(erro):
            with self.assertRaises(SystemExit) as falha:
                p.main()
            self.assertEqual(falha.exception.code, 2)
            self.assertIn("Nenhum envio", erro.getvalue())
            cli.assert_not_called()
        self.assertFalse(self.pasta.exists())

    def test_resultado_acompanha_clone_sem_quadro(self):
        relatorio = self.arquivo.parent / "resultado.md"
        relatorio.write_text("Rodada encerrada.")
        saida = io.StringIO()
        with contextlib.redirect_stdout(saida):
            p.mostrar("02")
        self.assertIn("rodada encerrada", saida.getvalue())
        self.assertIn(str(relatorio), saida.getvalue())
        self.assertNotIn("pendente", saida.getvalue())
        self.assertFalse(self.pasta.parent.exists())

    def test_prazo(self):
        with patch.object(p, "consultar", side_effect=subprocess.TimeoutExpired("agy", 120)) as cli:
            for _ in range(2):
                self.assertFalse(p.executar("02", "antigravity", self.dados))
            cli.assert_called_once()
            self.assertIn("tempo esgotado", (self.pasta / "estado.json").read_text())

    def test_trava(self):
        self.pasta.mkdir(parents=True)
        with (self.pasta / "trava").open("a") as lock, patch.object(p, "consultar") as cli:
            fcntl.flock(lock, fcntl.LOCK_EX)
            self.assertFalse(p.executar("02", "antigravity", self.dados))
            cli.assert_not_called()
