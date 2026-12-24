import json
import unittest
from ia.ponte import parse, prompt


class BridgeTest(unittest.TestCase):
    def test_schema_and_denied_events(self):
        choice = {"action": "DEFESA"}
        result = {"status": "SUCCESS", "structured_output": choice,
                  "response": json.dumps(choice), "usage": {"total_tokens": 91}}

        def encode(**changes):
            return json.dumps({"event": "result", "result": {**result, **changes}})

        self.assertEqual(("DEFESA", 91), parse(encode()))
        repeated = json.dumps(choice) + "\n" + json.dumps(choice)
        self.assertEqual(("DEFESA", 91), parse(encode(response=repeated)))
        for invalid in [encode(response=repeated + "\ntexto"), encode(response=repeated + '\n{"action":"SEGUIR"}'),
            encode(status="ERROR"), encode(structured_output={"action": "DEFESA "}),
            encode(structured_output={"action": "DEFESA", "cmd": "extra"}),
            encode(response='{"action":"DEFESA","action":"DEFESA"}'),
            encode(response='{"action":"ESPERAR"}'), encode() + "\n" + encode(),
            '{"event":"request_permission"}\n' + encode(),
            '{"event":"step_update","step_update":{"step_type":"run_command"}}\n' + encode(),
            '{"event":"step_update","step_update":{"step_type":"read_file"}}\n' + encode(),
            "", "not-json"
        ]:
            with self.subTest(invalid=invalid), self.assertRaises(ValueError):
                parse(invalid)

    def test_no_free_text(self):
        model = "gemini-helium-low"
        data = b"gemini-helium-low INICIO true false true"
        self.assertIn("kit", prompt(data, model))
        for invalid in [data + b"\n", data + b" extra", data.replace(b"INICIO", b"/nilo"),
                        data.replace(b"true", b"player"), data.replace(b"low", b"high")]:
            with self.assertRaises(ValueError):
                prompt(invalid, model)

    def test_bad_cli_envelope(self):
        for raw in ['{"event":"result","result":{"status":"SUCCESS","status":"ERROR"}}',
                    '{"event":"init"}\n{"event":"unknown"}']:
            with self.assertRaises(ValueError):
                parse(raw)

    def test_peer_identity(self):
        import socket
        import os
        from unittest.mock import patch
        from ia.ponte import same_user
        if not hasattr(socket, "SO_PEERCRED"):
            self.skipTest("Sem SO_PEERCRED")
        a, b = socket.socketpair()
        with a, b:
            self.assertTrue(same_user(a))
            with patch("ia.ponte.os.getuid", return_value=os.getuid() + 1):
                self.assertFalse(same_user(a))

    def test_cancellation_timeout_and_size_cap(self):
        import socket
        import subprocess
        import sys
        from ia.ponte import collect
        for failure, count in [(ConnectionAbortedError, 0), (TimeoutError, 0), (ValueError, 140000)]:
            a, b = socket.socketpair()
            with a, b, subprocess.Popen([sys.executable, "-c",
                    f"import time,sys; sys.stdout.buffer.write(b'x'*{count}); time.sleep(5)"],
                    stdout=subprocess.PIPE) as process:
                if failure == ConnectionAbortedError:
                    b.close()
                try:
                    with self.assertRaises(failure):
                        collect(process, a, 0.1 if failure == TimeoutError else 2)
                finally:
                    process.kill()

    def test_no_fallback_without_landlock(self):
        from unittest.mock import patch
        from ia.ponte import serve
        with patch("ia.ponte.shutil.which", return_value="/usr/bin/agy"), \
                patch("ia.ponte.restrict_execution", side_effect=OSError), \
                patch("ia.ponte.subprocess.Popen") as run, patch("ia.ponte.socket.socket") as sock:
            with self.assertRaises(OSError):
                serve("gemini-helium-low", 1)
            with self.assertRaises(ValueError):
                serve("--model", 1)
            run.assert_not_called()
            sock.assert_not_called()
