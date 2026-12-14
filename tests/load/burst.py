"""Bounded CI smoke measurements against the ephemeral loopback server only."""
import concurrent.futures
import math
import threading
import time
from http.client import HTTPConnection

def measure(page):
    cookie = "; ".join(c["name"]+"="+c["value"] for c in page.context.cookies())
    assert cookie and page.url.startswith("http://127.0.0.1:8080/")
    paths = ("applications?limit=10&q=Graduate", "dashboard")
    for index, path in enumerate(paths * 2):
        phase = "initial" if index < len(paths) else "repeat"
        gate = threading.Barrier(100, timeout=15)
        def sample(_):
            client = HTTPConnection("127.0.0.1", 8080, timeout=15)
            gate.wait()
            start = time.perf_counter()
            try:
                client.request("GET", "/api/v1/"+path, headers={"Cookie": cookie})
                with client.getresponse() as response:
                    assert response.status == 200 and response.headers.get_content_type() == "application/json"
                    response.read()
            finally:
                client.close()
            return (time.perf_counter()-start)*1000
        with concurrent.futures.ThreadPoolExecutor(max_workers=100) as pool:
            samples = sorted(pool.map(sample, range(100)))
        p95 = samples[math.ceil(.95*len(samples))-1]
        print(f"RELEASE: {phase} {path.split('?')[0]} 100 simultaneous reads, one account, p95 {p95:.0f} ms")
        if p95 >= 500:
            print("::warning::Latency exceeds pilot target. Keep production gated.")
