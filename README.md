# task_20261201

- API 명세: [docs/spec.md](docs/spec.md)
- 설계 문서: [docs/architecture.md](docs/architecture.md)

## 사용한 AI 도구

| 항목 | 내용 |
|---|---|
| 도구 | [Claude Code](https://claude.com/claude-code) (Anthropic CLI, v2.1.335) |
| 모델 | Claude Opus 5.5 (`claude-opus-5-5`) |

## AI 세션 기록

- AI와 주고받은 질문·답변은 [`ai-logs/`](ai-logs/)에 세션별 Markdown 파일(`<시작시각>_<세션ID>.md`)로 시간 순서대로 자동 기록됩니다.
- Claude Code 훅(`.claude/settings.json`의 UserPromptSubmit · Stop · SessionEnd)이 `.claude/hooks/ai_log.py`를 실행해, 매번 세션 transcript 전체를 다시 읽어 로그를 만들기 때문에 빠지거나 중복되는 내용이 없습니다.
