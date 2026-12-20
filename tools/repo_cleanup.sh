#!/usr/bin/env bash
set -euo pipefail

ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

MODE="--preview"
if [[ $# -gt 1 ]]; then
  echo "usage: tools/repo_cleanup.sh [--audit|--preview|--apply]" >&2
  exit 2
fi

if [[ $# -eq 1 ]]; then
  case "$1" in
    --audit|--preview|--apply)
      MODE="$1"
      ;;
    -h|--help)
      echo "usage: tools/repo_cleanup.sh [--audit|--preview|--apply]"
      echo "  --audit   full-project read-only audit; reports suspicious files only"
      echo "  --preview whitelist preview only; default mode"
      echo "  --apply   delete whitelist candidates only"
      exit 0
      ;;
    *)
      echo "usage: tools/repo_cleanup.sh [--audit|--preview|--apply]" >&2
      exit 2
      ;;
  esac
fi

audit_project() {
  echo "===== repo audit: full project, read-only ====="

  echo "--- root stray candidates ---"
  for item in *.log *.raw *.tmp *.bak *~ *.apk *.png *.jpg *.jpeg *.json *.txt; do
    [[ -e "$item" || -L "$item" ]] || continue
    case "$item" in
      AGENTS.md|README.md|CHANGELOG.md|PROJECT-CARDS.md|工程速查.md|build.gradle.kts|settings.gradle.kts|gradle.properties|local.properties|gradlew|gradlew.bat|.gitattributes|.gitignore)
        continue
        ;;
    esac
    echo "ROOT_STRAY $item"
  done

  echo "--- important-looking files inside .tmp ---"
  find . -path './.git' -prune -o -type f -path './.tmp*/*' \
    \( -name '*.java' -o -name '*.kt' -o -name '*.kts' -o -name '*.gradle' \
       -o -name '*.properties' -o -name '*.md' -o -name '*.p12' \
       -o -name '*.jks' -o -name '*.keystore' -o -name '*.apk' \
    \) -print

  echo "--- tracked junk candidates ---"
  git ls-files -z | while IFS= read -r -d '' file; do
    case "$file" in
      docs/screenshots/*|app/src/main/res/*)
        continue
        ;;
    esac
    case "$file" in
      *.log|*.raw|*.apk|*.bak|*.tmp|*~|build/*|*/build/*|dist/*|.tmp*/*|__pycache__/*|*/__pycache__/*)
        echo "TRACKED_JUNK $file"
        ;;
    esac
  done

  echo "--- ignored paths outside safe list ---"
  git status --ignored --short | awk '$1 == "!!" { print substr($0, 4) }' | while IFS= read -r path; do
    path=${path%/}
    case "$path" in
      .secrets|PROJECT-CARDS.md|deliverables|dist|local.properties|.gradle|build|app/build|__pycache__|tools/__pycache__|tools/tests/__pycache__|.oil-ui)
        continue
        ;;
    esac
    echo "IGNORED_UNEXPECTED $path"
  done

  echo "--- backup-like files ---"
  find . -path './.git' -prune -o -type f \
    \( -name '*.bak' -o -name '*.orig' -o -name '*.rej' -o -name '*~' \
    \) -print

  echo "--- large files over 5MB ---"
  find . -path './.git' -prune -o -type f -size +5M -print

  echo "===== repo audit done: read-only, nothing deleted ====="
}

cleanup_whitelist() {
  local apply="$1"
  local count=0

  for item in .tmp* build app/build .gradle __pycache__ tools/__pycache__ tools/tests/__pycache__ *.pyc *.log *.raw; do
    [[ -e "$item" || -L "$item" ]] || continue
    case "$item" in
      .git|.secrets|deliverables|PROJECT-CARDS.md|local.properties|dist|dist/*)
        echo "跳过保护项: $item"
        continue
        ;;
    esac
    count=$((count + 1))
    if [[ "$apply" == "1" ]]; then
      echo "删除: $item"
      rm -rf -- "$item"
    else
      echo "预览: $item"
    fi
  done

  echo "repo_cleanup done: apply=$apply candidates=$count"
}

case "$MODE" in
  --audit)
    audit_project
    ;;
  --preview)
    cleanup_whitelist 0
    ;;
  --apply)
    cleanup_whitelist 1
    ;;
esac
