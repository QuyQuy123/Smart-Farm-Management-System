"""Inventory FarmShift sources and validate agent-document links (standard library only)."""
from __future__ import annotations

import argparse
import ast
import json
from pathlib import Path
import re
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parents[2]
JAVA = ROOT / 'backendFarmShift/src/main/java/com/farmshift/backendFarmShift'
INVENTORY = ROOT / '.agents/references/source-inventory.md'
CACHE_MAP = ROOT / '.agents/references/cache-invalidation-map.md'


def read(path):
    return path.read_text(encoding='utf-8-sig')


def inventory():
    java = sorted(JAVA.rglob('*.java'))
    entities, collections, joins, ddl = {}, set(), set(), set()
    for path in java:
        source = read(path)
        if re.search(r'@Entity\b', source):
            match = re.search(r'@Table\s*\(\s*name\s*=\s*"([^"]+)"', source)
            if not match:
                raise ValueError(f'Entity needs table-name review: {path}')
            entities[match[1]] = path
        collections.update(re.findall(r'@CollectionTable\s*\(\s*name\s*=\s*"([^"]+)"', source))
        joins.update(re.findall(r'@JoinTable\s*\(\s*name\s*=\s*"([^"]+)"', source))
        ddl.update(re.findall(r'CREATE\s+TABLE\s+IF\s+NOT\s+EXISTS\s+([a-z_]+)', source, re.I))
    groups = {
        'controllers': [p for p in java if re.search(r'@RestController\b', read(p))],
        'service_java_files': sorted((JAVA / 'service').rglob('*.java')),
        'repository_interfaces': [p for p in (JAVA / 'repository').glob('*.java')
                                  if re.search(r'extends\s+JpaRepository\b', read(p))],
        'config_java_files': sorted((JAVA / 'config').glob('*.java')),
        'application_runners': [p for p in (JAVA / 'config').glob('*.java')
                                if re.search(r'implements\s+ApplicationRunner\b', read(p))],
        'backend_test_classes_files': [p for p in (ROOT / 'backendFarmShift/src/test').rglob('*.java')
                                       if re.search(r'@(Test|ParameterizedTest|RepeatedTest|TestFactory)\b', read(p))],
        'frontend_services': sorted((ROOT / 'frontendFarmShift/src/services').glob('*.js')),
        'frontend_utils': sorted((ROOT / 'frontendFarmShift/src/utils').glob('*.js')),
        'frontend_tests': sorted((ROOT / 'frontendFarmShift/src').rglob('*.test.*')),
        'ai_services': [p for p in (ROOT / 'aiServiceFarmShift/app/services').glob('*.py') if p.stem != '__init__'],
        'ai_test_files': sorted((ROOT / 'aiServiceFarmShift/tests').glob('test_*.py')),
    }
    ai_test_methods = sum(isinstance(node, (ast.FunctionDef, ast.AsyncFunctionDef))
                          and node.name.startswith('test_')
                          for path in groups['ai_test_files']
                          for node in ast.walk(ast.parse(read(path))))
    jdbc_only = ddl - entities.keys() - collections - joins
    tables = set(entities) | collections | joins | ddl
    counts = {key: len(paths) for key, paths in groups.items()}
    counts.update(entities=len(entities), collection_tables=len(collections), join_tables=len(joins),
                  jdbc_tables=len(jdbc_only), physical_tables=len(tables), ai_test_methods=ai_test_methods,
                  frontend_component_directories=sum(p.is_dir() for p in (ROOT / 'frontendFarmShift/src/components').iterdir()))
    return counts, groups, entities, collections, joins, jdbc_only


def render():
    counts, groups, entities, collections, joins, jdbc_only = inventory()
    out = ['# Kiểm kê sinh từ mã nguồn', '',
           '> Sinh bằng `python .agents/scripts/audit_context.py --write`; không sửa tay.',
           '> Đây là kiểm kê tĩnh, không phải kết quả chạy test hoặc schema live.', '',
           '## Số lượng và cách đếm', '', '| Khóa | Số lượng |', '| :--- | ---: |']
    out += [f'| `{key}` | {value} |' for key, value in counts.items()]
    out += ['', '`service_java_files` gồm cả interface, helper và handler; không đồng nghĩa số @Service bean.',
            '`backend_test_classes_files` đếm file có annotation test, không đếm số case runtime/parameterized.',
            '`ai_test_methods` đếm AST test_*; kết quả runner vẫn là căn cứ cuối cùng.', '',
            '## Bảng JPA', '', '| Bảng | Entity |', '| :--- | :--- |']
    out += [f'| `{table}` | [{path.stem}](../../{path.relative_to(ROOT).as_posix()}) |'
            for table, path in sorted(entities.items())]
    for label, tables in [('Collection tables', collections), ('Join tables', joins), ('JDBC-only tables', jdbc_only)]:
        out += ['', f'## {label}', '', ', '.join(f'`{table}`' for table in sorted(tables))]
    for key, paths in groups.items():
        out += ['', f'## {key}', '']
        for path in sorted(paths):
            target = '../../' + path.relative_to(ROOT).as_posix()
            suffix = ''
            if key == 'controllers':
                header = re.split(r'\bclass\s+\w+', read(path), maxsplit=1)[0]
                base = re.search(r'@RequestMapping\s*\((.*?)\)', header, re.S)
                suffix = ' — ' + ', '.join(f'`{s}`' for s in re.findall(r'"([^"]+)"', base[1])) if base else ' — mapping theo method'
            out.append(f'- [{path.name}]({target}){suffix}')
    return '\n'.join(out) + '\n'


def link_errors():
    errors = []
    documents = [ROOT / 'AGENTS.md', *sorted((ROOT / '.agents').rglob('*.md'))]
    for path in documents:
        for match in re.finditer(r'\[[^\]\n]*\]\(([^)\n]+)\)', read(path)):
            raw = unquote(match[1].strip().strip('<>'))
            if raw.startswith(('http://', 'https://', '#', 'mailto:', 'plugin:', 'app:')):
                continue
            raw = raw.split('#', 1)[0]
            if raw.startswith('file:///'):
                target = Path(raw[8:])
            elif re.match(r'^[A-Za-z]:[/\\]', raw):
                target = Path(raw)
            elif raw.startswith('/'):
                target = ROOT / raw.lstrip('/')
            else:
                target = path.parent / raw
            if not target.exists():
                errors.append(f'{path.relative_to(ROOT)}:{read(path)[:match.start()].count(chr(10)) + 1}: {raw}')
    return errors


def render_cache():
    source = read(ROOT / 'frontendFarmShift/src/services/dataCache.js')
    block = re.search(r'export const INVALIDATION_MATRIX = \{(.*?)\n\};', source, re.S)
    if not block:
        raise ValueError('INVALIDATION_MATRIX format changed; review the extractor')
    matrix = re.findall(r"'([^']+)'\s*:\s*\[([^\]]*)\]", block[1], re.S)
    if not matrix or len(matrix) != len(re.findall(r"^\s*'[^']+'\s*:", block[1], re.M)):
        raise ValueError('Incomplete invalidation matrix extraction')
    out = ['# Cache invalidation và đồng bộ realtime', '',
           '> Sinh từ dataCache.js bằng audit_context.py --write; không sửa tay bảng ánh xạ.',
           '> Nguồn: [dataCache](../../frontendFarmShift/src/services/dataCache.js), '
           '[api](../../frontendFarmShift/src/utils/api.js), '
           '[realtime rule](../rules/04-realtime-iot-and-push.md).', '',
           '## Hành vi hiện hành', '',
           '- GET có cache RAM + sessionStorage, TTL mặc định 5 phút, scope theo user, dedup promise và tách AbortSignal của caller.',
           '- shouldSkipCache: auth, AI trừ suggestions, voice, files/upload, export/excel-template, blob/arraybuffer hoặc skipCache=true. TTL suggestions được caller cấu hình riêng.',
           '- Mutation match tất cả trigger bằng URL không /api và không query; không match thì invalidate resource đầu đường dẫn. Không suy mọi trigger đều có /ai/suggestions.',
           '- api.js bỏ invalidate mutation phone-camera và iot/telemetry; GET IotEventLog dùng skipCache=true. /barns/{id}/camera và /iot-events vẫn match /barns.',
           '- unauthorized (FE hiện phát khi HTTP 401) clearAll; farmshift:ai-action dùng executed/actionType để quyết định invalidateAllFarmData. Không đồng nhất với việc backend chỉ broadcast AI khi executed=true.',
           '- STOMP /topic/farm-updates bỏ self echo bằng X-Client-Id; useRealtimeRefresh debounce 200ms, reconnect invalidate toàn farm.',
           '- Nhập hàng có thể tạo NCC/hàng/đơn vị và dùng Kho tổng: giữ invalidation rộng. Đổi tổng/order không chuyển hàng; xóa kho có chuyển nguyên lô và liên kết khu nên cần phạm vi invalidate rộng của /warehouse-categories.', '',
           f'## INVALIDATION_MATRIX — {len(matrix)} trigger prefixes', '',
           '| Mutation prefix | Prefix bị invalidate |', '| :--- | :--- |']
    for trigger, values in matrix:
        targets = re.findall(r"'([^']+)'", values)
        out.append(f'| `{trigger}` | ' + ', '.join(f'`{target}`' for target in targets) + ' |')
    out += ['', 'Ngoại lệ broadcast backend và import-excel preview/commit xem rule 04; '
            'cache invalidation không tự bảo đảm component reload nếu thiếu subscription phù hợp.']
    return '\n'.join(out) + '\n'


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--write', action='store_true', help='Regenerate source inventory and cache map')
    parser.add_argument('--check', action='store_true', help='Check inventory freshness and local Markdown links')
    args = parser.parse_args()
    if args.write:
        INVENTORY.write_text(render(), encoding='utf-8', newline='\n')
        CACHE_MAP.write_text(render_cache(), encoding='utf-8', newline='\n')
    if args.check:
        errors = link_errors()
        if not INVENTORY.exists() or read(INVENTORY) != render():
            errors.append('source-inventory.md is stale; run --write')
        if not CACHE_MAP.exists() or read(CACHE_MAP) != render_cache():
            errors.append('cache-invalidation-map.md is stale; run --write')
        if errors:
            print('\n'.join(errors))
            raise SystemExit(1)
        print('OK: source inventory/cache map are current; all agent-document local links exist.')
    if not args.check:
        print(json.dumps(inventory()[0], ensure_ascii=False, indent=2))


if __name__ == '__main__':
    main()
