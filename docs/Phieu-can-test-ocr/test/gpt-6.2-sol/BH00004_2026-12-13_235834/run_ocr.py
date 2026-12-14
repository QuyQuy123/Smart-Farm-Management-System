"""One-image real-provider run through the production sales OCR service; no DB writes."""
import asyncio
import hashlib
import json
from pathlib import Path
import sys
import time
from datetime import datetime, timezone, timedelta

sys.stdout.reconfigure(encoding="utf-8")
OUT = Path(__file__).resolve().parent
REPO = next(parent for parent in OUT.parents if (parent / "aiServiceFarmShift").is_dir())
sys.path.insert(0, str(REPO / "aiServiceFarmShift"))
from app.core.config import settings
from app.services import weight_slip_ocr as service


def save(name, value):
    (OUT / name).write_text(json.dumps(value, ensure_ascii=False, indent=2), encoding="utf-8")


async def main():
    original = service._post_openai
    calls = []
    async def recorded(payload):
        started = time.perf_counter()
        response = await original(payload)
        try:
            body = response.json()
        except ValueError:
            body = {"non_json_response": response.text[:2000]}
        calls.append({"request_model": payload.get("model"), "elapsed_seconds": round(time.perf_counter() - started, 3), "http_status": response.status_code, "response": body})
        save("provider_calls.json", calls)
        return response
    service._post_openai = recorded
    started = time.perf_counter()
    metadata = {"image": "BH00004.jpg", "configured_model": settings.OPENAI_MODEL,
                "started_at": datetime.now(timezone(timedelta(hours=7))).isoformat(),
                "service_sha256": hashlib.sha256(Path(service.__file__).read_bytes()).hexdigest(),
                "execution": "production extract_weight_slip function, real provider, original image bytes; no golden data sent to model"}
    save("metadata.json", metadata)
    try:
        result = await service.extract_weight_slip((REPO / "docs/Phieu-can-test-ocr/BH00004.jpg").read_bytes(), "image/jpeg")
        save("ocr_result.json", result)
        metadata["success"] = True
        print(json.dumps(result, ensure_ascii=False, indent=2), flush=True)
    except Exception as error:
        metadata.update(success=False, error_type=type(error).__name__, detail=getattr(error, "detail", str(error)))
        print(json.dumps({"success": False, "error_type": type(error).__name__, "detail": metadata["detail"]}, ensure_ascii=False), flush=True)
    finally:
        service._post_openai = original
        metadata.update(elapsed_seconds=round(time.perf_counter() - started, 3), provider_calls=len(calls))
        save("metadata.json", metadata)
        print("OUTPUT", str(OUT), flush=True)


if __name__ == "__main__":
    asyncio.run(main())
