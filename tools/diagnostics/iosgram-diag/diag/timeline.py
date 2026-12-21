"""Единая шкала времени: все события (действия, пробы, смена pid, ошибки) пишутся с epoch-меткой,
чтобы их можно было сопоставить со строками logcat (-v epoch)."""
import json, os, threading, time

class Timeline:
    def __init__(self, path):
        self.path = path
        self.lock = threading.Lock()
        self.f = open(path, "a", encoding="utf-8")
        self.scenario = None
        self.events = []

    def event(self, kind, **data):
        rec = {"t": round(time.time(), 3), "iso": time.strftime("%Y-%m-%dT%H:%M:%S"), "kind": kind}
        if self.scenario:
            rec["scenario"] = self.scenario
        rec.update(data)
        with self.lock:
            self.events.append(rec)
            if not self.f.closed:
                self.f.write(json.dumps(rec, ensure_ascii=False) + "\n")
                self.f.flush()
        return rec

    def close(self):
        try:
            self.f.close()
        except Exception:
            pass
