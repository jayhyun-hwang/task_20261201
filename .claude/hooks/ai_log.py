#!/usr/bin/env python3
"""Claude Code 세션의 질문/답변을 ai-logs/ 에 시간 순서대로 기록한다.

Claude Code 훅(UserPromptSubmit / Stop / SessionEnd)이 stdin 으로 넘겨주는 JSON 을 받아 실행되며,
매번 세션 transcript(JSONL) 전체를 다시 읽어 `ai-logs/<시작시각>_<세션ID 앞 8자>.md` 를 재생성한다.
→ 훅이 한두 번 누락되더라도 다음 실행 때 전체 대화가 빠짐없이, 중복 없이 복원된다.

기록 대상
  - 사용자 질문(직접 입력, 슬래시 명령, `!` 셸 입력, 작업 중 추가 입력)
  - Claude 답변 텍스트(중간 설명 포함, thinking·도구 호출 내용은 제외)
  - Claude 가 AskUserQuestion 으로 되물은 질문과 사용자의 선택, ExitPlanMode 계획
  - 사용자 중단(ESC) 표시
제외 대상: <system-reminder> 등 시스템 주입 컨텍스트, 스킬 본문 등 메타 메시지, 서브에이전트 대화.

수동 백필:  python3 .claude/hooks/ai_log.py --transcript <session.jsonl>
"""
import glob
import json
import os
import re
import sys
import tempfile
import traceback
from datetime import datetime

LOG_DIR_NAME = "ai-logs"
SCRIPT_ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

SYS_RE = re.compile(r"<system-reminder>.*?</system-reminder>", re.S)
PASTE_TAG_RE = re.compile(r"</?pasted_content[^>]*>")
SKIP_USER_MARKERS = (
    "<local-command-stdout>", "<local-command-stderr>", "<local-command-caveat>",
    "<bash-stdout>", "<bash-stderr>",
)
INTERRUPT_PREFIX = "[Request interrupted by user"


# ---------------------------------------------------------------- helpers
def parse_ts(value):
    if not value:
        return None
    try:
        return datetime.fromisoformat(value.replace("Z", "+00:00")).astimezone()
    except ValueError:
        return None


def fmt(dt, with_date=True):
    if dt is None:
        return "-"
    return dt.strftime("%Y-%m-%d %H:%M:%S" if with_date else "%H:%M:%S")


def norm(text):
    return re.sub(r"\s+", " ", text or "").strip()


def quote(text):
    return "\n".join("> " + line if line.strip() else ">" for line in text.splitlines())


def clean_user_text(text):
    text = SYS_RE.sub("", text)
    text = PASTE_TAG_RE.sub("", text)
    m = re.search(r"<command-name>(.*?)</command-name>", text, re.S)
    if m:
        cmd = m.group(1).strip()
        args = re.search(r"<command-args>(.*?)</command-args>", text, re.S)
        if args and args.group(1).strip():
            cmd += " " + args.group(1).strip()
        return "`" + cmd + "`"
    m = re.search(r"<bash-input>(.*?)</bash-input>", text, re.S)
    if m:
        return "`! " + m.group(1).strip() + "`"
    return text.strip("\n").rstrip()


def tool_result_text(content):
    if isinstance(content, str):
        return content
    if isinstance(content, list):
        return "\n".join(b.get("text", "") for b in content if isinstance(b, dict))
    return ""


# ---------------------------------------------------------------- transcript → events
def read_events(transcript_path):
    """transcript 를 시간순 이벤트 목록으로 변환한다."""
    events, meta = [], {"models": [], "version": None}
    ask_ids = set()
    seen = set()
    if not transcript_path or not os.path.exists(transcript_path):
        return events, meta

    with open(transcript_path, encoding="utf-8") as f:
        for line in f:
            try:
                e = json.loads(line)
            except ValueError:
                continue
            uid = e.get("uuid")
            if uid:
                if uid in seen:
                    continue
                seen.add(uid)
            if e.get("isSidechain"):
                continue
            etype = e.get("type")
            ts = parse_ts(e.get("timestamp"))
            if e.get("version"):
                meta["version"] = e["version"]

            if etype == "attachment":
                att = e.get("attachment") or {}
                if att.get("type") == "queued_command":
                    prompt = att.get("prompt")
                    if isinstance(prompt, list):
                        prompt = tool_result_text(prompt)
                    if isinstance(prompt, str) and prompt.strip():
                        events.append({"kind": "q", "ts": ts, "text": clean_user_text(prompt)})
                continue

            msg = e.get("message") or {}
            content = msg.get("content")

            if etype == "user":
                if e.get("isMeta") or e.get("isCompactSummary") or e.get("isVisibleInTranscriptOnly"):
                    continue
                if isinstance(content, list):
                    results = [b for b in content if isinstance(b, dict) and b.get("type") == "tool_result"]
                    if results:
                        for b in results:
                            if b.get("tool_use_id") in ask_ids:
                                answers = (e.get("toolUseResult") or {}).get("answers") if isinstance(e.get("toolUseResult"), dict) else None
                                if answers:
                                    body = "\n".join("- {} → **{}**".format(k, v) for k, v in answers.items())
                                else:
                                    body = tool_result_text(b.get("content")).strip()
                                events.append({"kind": "a", "ts": ts, "model": None,
                                               "text": "**🙋 사용자 응답**\n\n" + body})
                        continue
                    parts = []
                    for b in content:
                        if not isinstance(b, dict):
                            continue
                        if b.get("type") == "text":
                            parts.append(b.get("text", ""))
                        elif b.get("type") == "image":
                            parts.append("[이미지 첨부]")
                    text = "\n\n".join(p for p in parts if p)
                elif isinstance(content, str):
                    text = content
                else:
                    continue
                if any(marker in text for marker in SKIP_USER_MARKERS):
                    continue
                if text.strip().startswith(INTERRUPT_PREFIX):
                    events.append({"kind": "interrupt", "ts": ts})
                    continue
                text = clean_user_text(text)
                if text:
                    events.append({"kind": "q", "ts": ts, "text": text})

            elif etype == "assistant":
                model = msg.get("model")
                if model and model != "<synthetic>" and model not in meta["models"]:
                    meta["models"].append(model)
                if not isinstance(content, list):
                    continue
                for b in content:
                    if not isinstance(b, dict):
                        continue
                    btype = b.get("type")
                    if btype == "text":
                        text = (b.get("text") or "").strip()
                        if text and text != "No response requested.":
                            events.append({"kind": "a", "ts": ts, "model": model, "text": text})
                    elif btype == "tool_use" and b.get("name") == "AskUserQuestion":
                        ask_ids.add(b.get("id"))
                        lines = ["**❓ Claude 질문**", ""]
                        for q in (b.get("input") or {}).get("questions", []):
                            opts = " / ".join(o.get("label", "") for o in q.get("options", []))
                            lines.append("- {} _(선택지: {})_".format(q.get("question", ""), opts))
                        events.append({"kind": "a", "ts": ts, "model": model, "text": "\n".join(lines)})
                    elif btype == "tool_use" and b.get("name") == "ExitPlanMode":
                        plan = (b.get("input") or {}).get("plan")
                        if plan:
                            events.append({"kind": "a", "ts": ts, "model": model,
                                           "text": "**📋 제안한 계획**\n\n" + plan.strip()})
    return events, meta


def build_turns(events):
    turns = []
    for ev in events:
        if ev["kind"] == "q" or not turns:
            turns.append({"q": ev if ev["kind"] == "q" else None, "answers": [], "interrupted": False})
            if ev["kind"] == "q":
                continue
        if ev["kind"] == "a":
            turns[-1]["answers"].append(ev)
        elif ev["kind"] == "interrupt":
            turns[-1]["interrupted"] = True
    return turns


# ---------------------------------------------------------------- render
def render(session_id, turns, meta, pending=False):
    q_times = [t["q"]["ts"] for t in turns if t["q"] and t["q"]["ts"]]
    all_times = q_times + [a["ts"] for t in turns for a in t["answers"] if a["ts"]]
    start = min(all_times) if all_times else None
    end = max(all_times) if all_times else None
    n_q = sum(1 for t in turns if t["q"])

    out = [
        "# AI 세션 로그 · {}".format(fmt(start)[:16] if start else "-"),
        "",
        "| 항목 | 값 |",
        "|---|---|",
        "| 도구 | Claude Code{} |".format(" v" + meta["version"] if meta.get("version") else ""),
        "| 모델 | {} |".format(", ".join("`{}`".format(m) for m in meta["models"]) or "-"),
        "| 세션 ID | `{}` |".format(session_id),
        "| 기간 | {} ~ {} |".format(fmt(start), fmt(end)),
        "| 질문 수 | {} |".format(n_q),
        "",
        "> `.claude/hooks/ai_log.py` 가 Claude Code 훅(UserPromptSubmit · Stop · SessionEnd)에서 "
        "세션 transcript 를 읽어 자동 생성한 파일입니다. 직접 수정하면 다음 훅 실행 때 덮어씌워집니다.",
        "",
    ]

    q_no = 0
    for i, t in enumerate(turns):
        out += ["---", ""]
        if t["q"]:
            q_no += 1
            out += ["## Q{} · {}".format(q_no, fmt(t["q"]["ts"])), "", quote(t["q"]["text"]), ""]
        else:
            out += ["## (질문 없이 이어진 응답)", ""]

        answers = t["answers"]
        if answers:
            first, last = answers[0]["ts"], answers[-1]["ts"]
            models = [a["model"] for a in answers if a.get("model") and a["model"] != "<synthetic>"]
            span = fmt(first)
            if last and first and last != first:
                span += " ~ " + fmt(last, with_date=False)
            out += ["### 🤖 답변 · {}{}".format(span, " · `{}`".format(models[-1]) if models else ""), ""]
            out += ["\n\n".join(a["text"] for a in answers), ""]
        if t["interrupted"]:
            out += ["_(사용자가 응답 도중 중단함)_", ""]
        elif not answers:
            is_last = i == len(turns) - 1
            out += ["_(답변 대기 중)_" if (is_last and pending) else
                    "_(답변 없음 — 응답 전에 취소되었거나 질문이 다시 입력됨)_", ""]
    return "\n".join(out).rstrip() + "\n", start


def log_path(log_dir, session_id, start):
    short = session_id[:8]
    existing = sorted(glob.glob(os.path.join(log_dir, "*_{}.md".format(short))))
    if existing:
        return existing[0]
    stamp = (start or datetime.now().astimezone()).strftime("%Y%m%d-%H%M%S")
    return os.path.join(log_dir, "{}_{}.md".format(stamp, short))


def write_if_changed(path, content):
    if os.path.exists(path):
        with open(path, encoding="utf-8") as f:
            if f.read() == content:
                return
    fd, tmp = tempfile.mkstemp(dir=os.path.dirname(path), prefix=".ai_log_", suffix=".tmp")
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        f.write(content)
    os.replace(tmp, path)


# ---------------------------------------------------------------- main
def main():
    payload = {}
    if "--transcript" in sys.argv:
        path = sys.argv[sys.argv.index("--transcript") + 1]
        payload = {"transcript_path": path,
                   "session_id": os.path.splitext(os.path.basename(path))[0],
                   "hook_event_name": "Manual"}
    else:
        raw = sys.stdin.read()
        payload = json.loads(raw) if raw.strip() else {}

    root = os.environ.get("CLAUDE_PROJECT_DIR") or SCRIPT_ROOT
    log_dir = os.path.join(root, LOG_DIR_NAME)
    os.makedirs(log_dir, exist_ok=True)

    session_id = payload.get("session_id") or "unknown"
    event = payload.get("hook_event_name", "")
    events, meta = read_events(payload.get("transcript_path"))
    now = datetime.now().astimezone()

    # UserPromptSubmit 시점엔 방금 입력한 질문이 아직 transcript 에 없을 수 있다.
    pending = False
    if event == "UserPromptSubmit" and payload.get("prompt"):
        prompt = clean_user_text(payload["prompt"])
        last = events[-1] if events else None
        already = last is not None and last["kind"] == "q" and norm(last["text"]) == norm(prompt)
        if prompt and not already:
            events.append({"kind": "q", "ts": now, "text": prompt})
        pending = True

    # Stop 시점엔 마지막 답변이 아직 transcript 에 기록되지 않았을 수 있다.
    if event == "Stop" and payload.get("last_assistant_message"):
        final = payload["last_assistant_message"].strip()
        recent = " ".join(norm(e.get("text")) for e in events[-5:] if e["kind"] == "a")
        if final and norm(final) not in recent:
            events.append({"kind": "a", "ts": now, "model": None, "text": final})

    turns = build_turns(events)
    if not turns:
        return
    content, start = render(session_id, turns, meta, pending=pending)
    write_if_changed(log_path(log_dir, session_id, start), content)


if __name__ == "__main__":
    try:
        main()
    except Exception:  # 로깅 실패가 Claude Code 작업을 막지 않도록 항상 정상 종료
        try:
            root = os.environ.get("CLAUDE_PROJECT_DIR") or SCRIPT_ROOT
            with open(os.path.join(root, LOG_DIR_NAME, ".hook-errors.log"), "a", encoding="utf-8") as f:
                f.write("[{}]\n{}\n".format(datetime.now().isoformat(), traceback.format_exc()))
        except Exception:
            pass
    sys.exit(0)
