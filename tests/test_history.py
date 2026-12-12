import unittest
from unittest.mock import AsyncMock, patch

import httpx
from api import app as backend


class HistoryTest(unittest.IsolatedAsyncioTestCase):
    async def test_single_day(self):
        transport = httpx.ASGITransport(app=backend.app)
        async with httpx.AsyncClient(transport=transport, base_url="http://test") as client:
            request = AsyncMock(return_value={"code": 0, "data": {}})
            with patch.object(backend, "station_request", request):
                invalid = await client.get("/api/history?day=2026-02-30")
                self.assertEqual(invalid.status_code, 422)
                request.assert_not_called()
                response = await client.get("/api/history?day=2026-02-01")
                self.assertEqual(response.json(), {"code": 0, "data": {}})
                options = request.call_args.args[1]
                self.assertEqual(options["start_date"], "2026-02-01 00:00:00")
                self.assertEqual(options["end_date"], "2026-02-01 23:59:59")
