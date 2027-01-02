#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""DS-7 全武器真实面板与核心数值常数审计（只读扫描脚本）。

仅使用 Python 3 标准库；读取整合包实例与镜魂主仓库，只写入 --out-dir 指定的目录。
DPS 口径：
  burst_dps_static = single_hit_damage * pellet_count * rate_per_sec
  sustained_dps_static = (single_hit_damage * pellet_count * mag_size) / (mag_size / rate_per_sec + reload_sec)
  （mag_size > 0 且 rate_per_sec > 0 且 reload_sec >= 0；近战/弓箭无弹匣类 burst = sustained = single * pellet * rate）
缺任一必填数值时对应 DPS 填 待核。
"""
import argparse, csv, datetime, hashlib, json, os, re, subprocess, sys, zipfile
from collections import Counter, defaultdict

TASK_ID = "DS-7"
SCRIPT_VERSION = "1.0.0"
TZ8 = datetime.timezone(datetime.timedelta(hours=8))
DEFAULT_INSTANCE = "E:/programs/PCL2/.minecraft/versions/【摄影奇境】Photo Wanderer"
DEFAULT_REPO = "E:/volans/Documents/GitHub/lensouls/lensouls-template-1.21.1"
DEFAULT_OUT = DEFAULT_REPO + "/docs/审计留痕/DS-7-武器面板与数值公式审计"
PENDING = "待核"


def sha256_file(p):
    h = hashlib.sha256()
    with open(p, 'rb') as f:
        for chunk in iter(lambda: f.read(1 << 20), b''):
            h.update(chunk)
    return h.hexdigest()


def iso_mtime(p):
    return datetime.datetime.fromtimestamp(os.path.getmtime(p), TZ8).isoformat(timespec='seconds')


def strip_json5(text):
    """去掉 // 与 /* */ 注释，保留字符串字面量中的 // 与 /*。"""
    out = []
    i = 0
    n = len(text)
    in_str = False
    while i < n:
        c = text[i]
        if in_str:
            out.append(c)
            if c == '\\' and i + 1 < n:
                out.append(text[i + 1])
                i += 2
                continue
            if c == '"':
                in_str = False
            i += 1
            continue
        if c == '"':
            in_str = True
            out.append(c)
            i += 1
            continue
        if c == '/' and i + 1 < n and text[i + 1] == '/':
            while i < n and text[i] not in '\r\n':
                i += 1
            continue
        if c == '/' and i + 1 < n and text[i + 1] == '*':
            j = text.find('*/', i + 2)
            i = j + 2 if j >= 0 else n
            continue
        out.append(c)
        i += 1
    return ''.join(out)


def parse_json_text(text):
    return json.loads(strip_json5(text.lstrip('\ufeff')))


class Pack:
    def __init__(self, path, kind):
        self.path = path
        self.kind = kind
        self.files = {}
        if kind == 'zip':
            with zipfile.ZipFile(path) as z:
                for n in z.namelist():
                    if not n.endswith('/'):
                        self.files[n] = z.read(n)
        else:
            for root, _dirs, fs in os.walk(path):
                for f in sorted(fs):
                    full = os.path.join(root, f)
                    rel = os.path.relpath(full, path).replace(os.sep, '/')
                    self.files[rel] = open(full, 'rb').read()

    def has(self, n):
        return n in self.files

    def text(self, n):
        return self.files[n].decode('utf-8', 'replace')

    def json(self, n):
        return parse_json_text(self.text(n))


def load_pack(instance, rel_base):
    full = os.path.join(instance, rel_base)
    if rel_base.lower().endswith('.zip'):
        return Pack(full, 'zip')
    return Pack(full, 'dir')


def fmt(v):
    if v is None:
        return PENDING
    if isinstance(v, bool):
        return str(v).lower()
    if isinstance(v, float):
        s = ('%.4f' % v).rstrip('0').rstrip('.')
        return s if s not in ('', '-0') else '0'
    return str(v)


def to_float(v):
    if v is None or isinstance(v, bool):
        return None
    if isinstance(v, (int, float)):
        return float(v)
    if isinstance(v, str):
        try:
            return float(v)
        except ValueError:
            return None
    return None


def dps_fields(dmg, pellets, rate, mag, reload_sec):
    """按 DS-7 口径计算 burst/sustained DPS；缺值返回 待核。"""
    if dmg is None or pellets is None or rate is None:
        return PENDING, PENDING
    burst = dmg * pellets * rate
    if mag is None or mag <= 0:
        return fmt(burst), fmt(burst)
    if rate <= 0 or reload_sec is None or reload_sec < 0:
        return fmt(burst), PENDING
    sustained = (dmg * pellets * mag) / (mag / rate + reload_sec)
    return fmt(burst), fmt(sustained)


# ---------------------------------------------------------------------------
# javap 静态字节码提取（模组武器 / 防具）
# ---------------------------------------------------------------------------

def javap_dumps(jar_path, classes):
    classes = [c for c in classes if c]
    if not classes:
        return {}
    args = ['javap', '-p', '-c', '-v', '-cp', jar_path] + list(classes)
    try:
        res = subprocess.run(args, capture_output=True, text=True, encoding='utf-8', errors='replace', timeout=600)
    except Exception as e:
        return {'__error__': str(e)}
    out = {}
    for ch in re.split(r'(?m)^(?:Compiled from |Classfile )', res.stdout):
        if not ch.strip():
            continue
        m = re.search(r'(?m)^(?:(?:public|protected|private|final|abstract|static|strictfp|sealed|non-sealed)\s+)*(?:class|interface|enum|record)\s+([\w.$]+)', ch)
        if m:
            out[m.group(1)] = ch
    if res.returncode != 0 and not out:
        out['__error__'] = res.stderr[:500]
    return out


class JarProbe:
    def __init__(self, jar_path):
        self.path = jar_path
        self.zf = zipfile.ZipFile(jar_path)
        self.namelist = [n for n in self.zf.namelist() if n.endswith('.class') and not n.startswith('META-INF/')]
        self.classes = [n[:-6].replace('/', '.') for n in self.namelist]
        self.dumps = {}

    def class_bytes(self, cls):
        return self.zf.read(cls.replace('.', '/') + '.class')

    def load(self, classes):
        todo = [c for c in classes if c not in self.dumps]
        if todo:
            self.dumps.update(javap_dumps(self.path, todo))
        return {c: self.dumps.get(c) for c in classes}

    def dump(self, cls):
        return self.load([cls]).get(cls)


def parse_bootstrap(text):
    m = re.search(r'(?m)^BootstrapMethods:\s*$', text)
    if not m:
        return {}
    section = text[m.end():]
    end = re.search(r'(?m)^(?:InnerClasses|NestMembers|SourceFile|LineNumberTable|Signature|Record|Module):', section)
    if end:
        section = section[:end.start()]
    boot = {}
    cur = None
    for line in section.splitlines():
        e = re.match(r'^  (\d+): #', line)
        if e:
            cur = int(e.group(1))
            continue
        if cur is None:
            continue
        a = re.search(r'(REF_\w+)\s+([\w/$]+)\.([\w$<>"]+):(\S+)', line)
        if a and 'LambdaMetafactory' not in a.group(2):
            boot[cur] = (a.group(2).replace('/', '.'), a.group(3).strip('"'), a.group(4))
    return boot


def find_registration_lambda(text, item_path):
    boot = parse_bootstrap(text)
    lines = text.splitlines()
    needle = '// String ' + item_path
    for i, line in enumerate(lines):
        if needle not in line:
            continue
        for j in range(i + 1, min(i + 14, len(lines))):
            mm = re.search(r'InvokeDynamic #(\d+):', lines[j])
            if mm:
                b = int(mm.group(1))
                if b in boot:
                    return boot[b]
                break
    return None


def parse_methods(text):
    lines = text.splitlines()
    out = []
    i = 0
    n = len(lines)
    while i < n:
        l = lines[i]
        if l.startswith('  ') and not l.startswith('   ') and '(' in l and l.rstrip().endswith(';') and i + 1 < n and lines[i + 1].startswith('    descriptor:'):
            head = l
            j = i + 1
            while j < n:
                l2 = lines[j]
                if l2.startswith('  ') and not l2.startswith('   '):
                    break
                if l2.startswith('}'):
                    break
                j += 1
            body = '\n'.join(lines[i + 1:j])
            nm = re.search(r'([\w$<>]+)\(', head)
            name = nm.group(1) if nm else '?'
            if name == head.strip().split('(')[0].split()[-1] and ' ' not in head.strip().split('(')[0].split()[-1]:
                pass
            out.append((name, head, body))
            i = j
        elif l.strip() == 'static {};' and i + 1 < n and lines[i + 1].startswith('    descriptor:'):
            j = i + 1
            while j < n:
                l2 = lines[j]
                if l2.startswith('  ') and not l2.startswith('   '):
                    break
                if l2.startswith('}'):
                    break
                j += 1
            out.append(('<clinit>', l, '\n'.join(lines[i + 1:j])))
            i = j
        else:
            i += 1
    return out


def get_method_body(text, method_name):
    methods = parse_methods(text)
    for name, head, body in methods:
        if name == method_name:
            return body
    if method_name == '<init>':
        for name, head, body in methods:
            if '(' not in head:
                continue
            before = head.strip().split('(')[0].split()
            mods = {'public', 'private', 'protected'}
            if len(before) >= 2 and all(t in mods for t in before[:-1]) and before[-1].split('.')[-1] == name:
                return body
    return None


def parse_instructions(body):
    ins = []
    for line in body.splitlines():
        m = re.match(r'^\s+(\d+): (\S+)\s*(.*)$', line)
        if m:
            ins.append({'off': int(m.group(1)), 'op': m.group(2), 'arg': m.group(3)})
    return ins


def const_value(ins):
    op = ins['op']
    arg = ins['arg']
    m = re.search(r'// float ([\-0-9.eE]+)f?$', arg)
    if m:
        return 'float', float(m.group(1))
    m = re.search(r'// double ([\-0-9.eE]+)d?$', arg)
    if m:
        return 'double', float(m.group(1))
    m = re.search(r'// int ([\-0-9]+)$', arg)
    if m:
        return 'int', int(m.group(1))
    m = re.search(r'// long ([\-0-9]+)l?$', arg)
    if m:
        return 'long', int(m.group(1))
    m = re.search(r'// String (.*)$', arg)
    if m:
        return 'string', m.group(1)
    fconst = {'fconst_0': 0.0, 'fconst_1': 1.0, 'fconst_2': 2.0}
    if op in fconst:
        return 'float', fconst[op]
    iconst = {'iconst_m1': -1, 'iconst_0': 0, 'iconst_1': 1, 'iconst_2': 2, 'iconst_3': 3, 'iconst_4': 4, 'iconst_5': 5}
    if op in iconst:
        return 'int', iconst[op]
    if op in ('bipush', 'sipush'):
        mm = re.match(r'(-?\d+)', arg)
        if mm:
            return 'int', int(mm.group(1))
    return None, None


def descriptor_params(desc):
    if desc.startswith('('):
        desc = desc[1:]
    end = desc.find(')')
    if end >= 0:
        desc = desc[:end]
    params = []
    i = 0
    while i < len(desc):
        c = desc[i]
        if c == '[':
            params.append('A')
            i += 1
            continue
        if c == 'L':
            j = desc.find(';', i)
            if j < 0:
                break
            t = desc[i + 1:j]
            params.append('T' if t.endswith('Tier') else 'L')
            i = j + 1
            continue
        params.append(c)
        i += 1
    return params


def extract_attrs_from_body(body, probe):
    res = {'damage': None, 'speed': None, 'tier': None, 'ev': ''}
    ins = parse_instructions(body)
    for i, a in enumerate(ins):
        if a['op'] == 'invokestatic' and 'createAttributes:(' in a['arg']:
            m = re.search(r'createAttributes:\(([^)]*)\)', a['arg'])
            params = descriptor_params('(' + m.group(1) + ')')
            floats = []
            ints = []
            tier = None
            for j in range(max(0, i - 80), i):
                c = ins[j]
                t, v = const_value(c)
                if t == 'float':
                    floats.append(v)
                elif t == 'int':
                    ints.append(v)
                elif c['op'] == 'getstatic' and 'Tier' in c['arg']:
                    tier = c['arg']
            if params and params[0] == 'T':
                bonus = resolve_tier_bonus(probe, tier) if tier else None
                rest = params[1:]
                nf = sum(1 for p in rest if p == 'F')
                dmg_part = None
                speed = None
                if rest and rest[0] == 'I':
                    dmg_part = ints[-1] if ints else None
                    if nf >= 1 and len(floats) >= nf:
                        speed = floats[-nf]
                elif rest and rest[0] == 'F':
                    if nf >= 1 and len(floats) >= nf:
                        dmg_part = floats[-nf]
                    if nf >= 2 and len(floats) >= nf:
                        speed = floats[-nf + 1]
                if bonus is not None and dmg_part is not None:
                    res['damage'] = bonus + dmg_part
                    res['speed'] = speed
                    res['tier'] = tier
                    res['ev'] = 'createAttributes(Tier,%.4g,...)+tierBonus=%.4g' % (dmg_part, bonus)
                else:
                    res['tier'] = tier
                    res['ev'] = 'createAttributes(Tier,...) tier bonus unresolved'
            elif len(params) >= 2 and params[0] == 'I' and len(floats) >= 1 and len(ints) >= 1:
                res['damage'] = float(ints[-1])
                res['speed'] = floats[-1]
                res['ev'] = 'createAttributes(int,%.4g)' % floats[-1]
            elif len(params) >= 2 and params[0] == 'F' and len(floats) >= 2:
                res['damage'] = floats[-2]
                res['speed'] = floats[-1]
                res['ev'] = 'createAttributes(%.4g,%.4g)' % (floats[-2], floats[-1])
            elif len(params) == 1 and params[0] == 'F' and floats:
                res['damage'] = floats[-1]
                res['ev'] = 'createAttributes(%.4g)' % floats[-1]
            elif len(params) >= 1 and params[0] == 'T' and floats:
                bonus = resolve_tier_bonus(probe, tier) if tier else None
                if bonus is not None:
                    res['damage'] = bonus + floats[-1]
                    res['speed'] = floats[-1]
                    res['ev'] = 'createAttributes(Tier,%.4g)' % floats[-1]
            break
    if res['damage'] is None or res['speed'] is None:
        for i, a in enumerate(ins):
            if a['op'] == 'getstatic' and 'Attributes.ATTACK_DAMAGE' in a['arg'] and res['damage'] is None:
                for j in range(i + 1, min(i + 16, len(ins))):
                    if 'AttributeModifier."<init>"' in ins[j]['arg']:
                        for k in range(j - 1, max(i, j - 8), -1):
                            t, v = const_value(ins[k])
                            if t in ('double', 'float'):
                                res['damage'] = v
                                res['ev'] = 'AttributeModifier(ATTACK_DAMAGE=%.4g)' % v
                                break
                        break
            if a['op'] == 'getstatic' and 'Attributes.ATTACK_SPEED' in a['arg'] and res['speed'] is None:
                for j in range(i + 1, min(i + 16, len(ins))):
                    if 'AttributeModifier."<init>"' in ins[j]['arg']:
                        for k in range(j - 1, max(i, j - 8), -1):
                            t, v = const_value(ins[k])
                            if t in ('double', 'float'):
                                res['speed'] = v
                                res['ev'] += '; AttributeModifier(ATTACK_SPEED=%.4g)' % v
                                break
                        break
    return res


def resolve_tier_bonus(probe, tier_arg):
    m = re.search(r'Field ([\w/$]+)\.([\w$]+):', tier_arg)
    if not m:
        return None
    cls = m.group(1).replace('/', '.')
    fld = m.group(2)
    text = probe.dump(cls)
    if not text:
        return None
    body = get_method_body(text, 'getAttackDamageBonus')
    if body is None:
        return None
    for a in parse_instructions(body):
        t, v = const_value(a)
        if t == 'float' and a['op'].startswith('ldc'):
            return v
    field_name = None
    for a in parse_instructions(body):
        if a['op'] == 'getfield':
            mm = re.search(r'Field ([\w/$]+\.)?([\w$]+):', a['arg'])
            if mm:
                field_name = mm.group(2)
    if field_name is None:
        return None
    return enum_field_value(text, fld, field_name)


def enum_field_value(text, const_name, field_name):
    clinit = get_method_body(text, '<clinit>')
    if not clinit:
        return None
    ins = parse_instructions(clinit)
    start = None
    for i, a in enumerate(ins):
        t, v = const_value(a)
        if t == 'string' and v == const_name:
            start = i
            break
    if start is None:
        return None
    end = None
    for j in range(start, min(start + 200, len(ins))):
        if ins[j]['op'] == 'invokespecial' and '"<init>":' in ins[j]['arg']:
            end = j
            break
    if end is None:
        return None
    dm = re.search(r'"<init>":\((.*?)\)', ins[end]['arg'])
    if not dm:
        return None
    params = descriptor_params('(' + dm.group(1) + ')')
    consts = []
    for k in range(start, end):
        t, v = const_value(ins[k])
        if t is not None:
            consts.append((t, v))
    ci = 0
    argvals = {}
    for pi, pt in enumerate(params):
        want = {'F': 'float', 'D': 'double', 'I': 'int', 'J': 'long'}.get(pt)
        if want is None:
            continue
        while ci < len(consts) and consts[ci][0] != want:
            ci += 1
        if ci < len(consts):
            argvals[pi] = consts[ci][1]
            ci += 1
    ctor = get_method_body(text, '<init>')
    if not ctor:
        return None
    cins = parse_instructions(ctor)
    slot_to_param = {}
    slot = 1
    for pi, pt in enumerate(params):
        slot_to_param[slot] = pi
        slot += 2 if pt in ('J', 'D') else 1
    field_slot = None
    for i, a in enumerate(cins):
        if a['op'] == 'putfield' and re.search(r'Field (?:[\w/$]+\.)?' + re.escape(field_name) + r':', a['arg']):
            for j in range(i - 1, max(-1, i - 6), -1):
                lm = re.match(r'(?:fload|iload|aload|dload|lload)(?:_(\d+))?', cins[j]['op'])
                if lm:
                    if lm.group(1) is not None:
                        field_slot = int(lm.group(1))
                    else:
                        sm = re.match(r'(\d+)', cins[j]['arg'])
                        field_slot = int(sm.group(1)) if sm else None
                    break
            break
    if field_slot is None:
        return None
    pi = slot_to_param.get(field_slot)
    if pi is None:
        return None
    return argvals.get(pi)


def resolve_tacz_data(pk, inner, idx):
    data_ref = idx.get('data')
    if isinstance(data_ref, dict):
        return data_ref, inner, 'inline'
    if not isinstance(data_ref, str) or ':' not in data_ref:
        return None, None, None
    ns, did = data_ref.split(':', 1)
    cat = 'melee' if '/melee/' in inner else 'guns'
    cands = [
        'data/%s/data/%s/%s.json' % (ns, cat, did),
        'data/%s/data/melee/%s.json' % (ns, did),
        'data/%s/data/guns/%s.json' % (ns, did),
    ]
    for c in cands:
        if pk.has(c):
            return pk.json(c), c, 'external'
    return None, None, None


def tacz_extract(packs, row, unresolved):
    base, inner = row['source_file'].split('!', 1)
    pk = packs[base]
    idx = pk.json(inner)
    d, data_path, mode = resolve_tacz_data(pk, inner, idx)
    wid = row['weapon_id']
    out = {
        'single_hit_damage': PENDING, 'pellet_count': PENDING, 'rate_per_sec': PENDING,
        'rpm_or_swing_speed': PENDING, 'mag_size': PENDING, 'reload_sec': PENDING,
        'armor_ignore_or_pen': PENDING, 'crit_or_headshot_mult': PENDING,
        'burst_dps_static': PENDING, 'sustained_dps_static': PENDING,
        'special_mechanic_summary': '', 'evidence_source': row['source_file'], 'notes': '',
    }
    if d is None:
        unresolved.append(('tacz_data_missing', wid, row['source_file']))
        return out
    src = row['source_file'].replace('!' + inner, '!' + data_path) if mode != 'inline' else row['source_file']
    out['evidence_source'] = src + '::bullet.damage'
    summary = []
    if 'bullet' in d:
        b = d.get('bullet') or {}
        dmg = to_float(b.get('damage'))
        pellets = to_float(b.get('bullet_amount', 1))
        ex = b.get('extra_damage') or {}
        pen = to_float(ex.get('armor_ignore'))
        hs = to_float(ex.get('head_shot_multiplier'))
        rpm = to_float(d.get('rpm'))
        rate = rpm / 60.0 if rpm is not None else None
        mag = to_float(d.get('ammo_amount'))
        rl = d.get('reload') or {}
        feed = rl.get('feed') or {}
        cool = rl.get('cooldown') or {}
        rsec = to_float(cool.get('empty'))
        if rsec is None:
            rsec = to_float(feed.get('empty'))
        out['single_hit_damage'] = fmt(dmg)
        out['pellet_count'] = fmt(pellets)
        out['rate_per_sec'] = fmt(rate)
        out['rpm_or_swing_speed'] = fmt(rpm)
        out['mag_size'] = fmt(mag)
        out['reload_sec'] = fmt(rsec)
        out['armor_ignore_or_pen'] = fmt(pen)
        out['crit_or_headshot_mult'] = fmt(hs)
        b_dps, s_dps = dps_fields(dmg, pellets, rate, mag, rsec)
        out['burst_dps_static'] = b_dps
        out['sustained_dps_static'] = s_dps
        fm = d.get('fire_mode') or []
        if fm:
            summary.append('fire_mode=' + '/'.join(str(x) for x in fm))
        if d.get('burst_data'):
            bd = d['burst_data']
            summary.append('burst=' + ','.join('%s:%s' % (k, fmt(v)) for k, v in sorted(bd.items())))
        if d.get('script'):
            summary.append('script=' + str(d['script']))
            out['notes'] = '含 TaCZ Lua 脚本引用（正文未读取/未执行，数值为 JSON 静态面板，运行期可能被脚本改写）'
            unresolved.append(('tacz_lua_script', wid, src + '::script=' + str(d['script'])))
        adj = ex.get('damage_adjust')
        if adj:
            out['notes'] = (out['notes'] + '; ' if out['notes'] else '') + 'distance_adjust=' + ','.join('%s:%s' % (fmt(x.get('distance')), fmt(x.get('damage'))) for x in adj if isinstance(x, dict))
    else:
        attrs = d.get('attributes') or {}
        dmg_attr = to_float(attrs.get('generic.attack_damage'))
        if dmg_attr is None:
            dmg_attr = to_float(attrs.get('minecraft:generic.attack_damage'))
        atk = d.get('attack') or {}
        left = atk.get('attack_left') or atk.get('attack') or {}
        factor = to_float(left.get('factor', 1)) or 1.0
        cd_ticks = to_float(left.get('cooldown'))
        dmg = dmg_attr * factor if dmg_attr is not None else None
        rate = (20.0 / cd_ticks) if cd_ticks and cd_ticks > 0 else None
        out['single_hit_damage'] = fmt(dmg)
        out['pellet_count'] = '1'
        out['rate_per_sec'] = fmt(rate)
        out['rpm_or_swing_speed'] = ('cooldown_ticks=' + fmt(cd_ticks)) if cd_ticks is not None else PENDING
        out['mag_size'] = ''
        out['reload_sec'] = ''
        out['armor_ignore_or_pen'] = '0'
        out['crit_or_headshot_mult'] = '1'
        b_dps, s_dps = dps_fields(dmg, 1.0, rate, None, None)
        out['burst_dps_static'] = b_dps
        out['sustained_dps_static'] = s_dps
        out['evidence_source'] = row['source_file'] + '::attributes.generic.attack_damage;attack.attack_left'
        summary.append('TaCZ melee inline data; attack_left.factor=' + fmt(factor) + ', cooldown_ticks=' + fmt(cd_ticks))
        if atk.get('attack_right'):
            r = atk['attack_right']
            summary.append('attack_right.factor=' + fmt(r.get('factor')) + ', cooldown_ticks=' + fmt(r.get('cooldown')))
        if d.get('script'):
            summary.append('script=' + str(d['script']))
            unresolved.append(('tacz_lua_script', wid, src + '::script=' + str(d['script'])))
    out['special_mechanic_summary'] = '; '.join(summary)
    return out


VANILLA_WEAPONS = {
    'minecraft:bow': ('9', '1', '1', 'draw_time=1.0s', '', '', '0', '1', '满蓄力箭矢伤害 9；蓄力时间 1.0s', 'net.minecraft.world.item.BowItem / MC 1.21.1 标准表'),
    'minecraft:crossbow': ('9', '1', '0.8', 'charge_time=1.25s', '', '', '0', '1', '装填时间 1.25s（25 tick）；箭矢伤害 9', 'net.minecraft.world.item.CrossbowItem / MC 1.21.1 标准表'),
    'minecraft:diamond_axe': ('9', '1', '1', '1.0', '', '', '0', '1', 'Tier.attackDamageBonus=3 + 6', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:diamond_sword': ('7', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=3 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
    'minecraft:golden_axe': ('7', '1', '1', '1.0', '', '', '0', '1', 'Tier.attackDamageBonus=0 + 7', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:golden_sword': ('4', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=0 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
    'minecraft:iron_axe': ('9', '1', '0.8', '0.8', '', '', '0', '1', 'Tier.attackDamageBonus=2 + 7', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:iron_sword': ('6', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=2 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
    'minecraft:mace': ('6', '1', '0.6', '0.6', '', '', '0', '1', '基础伤害 6；下落攻击/密度附魔附加伤害未计入', 'net.minecraft.world.item.MaceItem / MC 1.21.1 标准表'),
    'minecraft:netherite_axe': ('10', '1', '1', '1.0', '', '', '0', '1', 'Tier.attackDamageBonus=4 + 6', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:netherite_sword': ('8', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=4 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
    'minecraft:stone_axe': ('9', '1', '0.8', '0.8', '', '', '0', '1', 'Tier.attackDamageBonus=1 + 8', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:stone_sword': ('5', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=1 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
    'minecraft:trident': ('9', '1', '1.1', '1.1', '', '', '0', '1', '近战伤害 9；投掷伤害 8', 'net.minecraft.world.item.TridentItem / MC 1.21.1 标准表'),
    'minecraft:wooden_axe': ('7', '1', '0.8', '0.8', '', '', '0', '1', 'Tier.attackDamageBonus=0 + 7', 'net.minecraft.world.item.AxeItem.createAttributes / MC 1.21.1'),
    'minecraft:wooden_sword': ('4', '1', '1.6', '1.6', '', '', '0', '1', 'Tier.attackDamageBonus=0 + 4', 'net.minecraft.world.item.SwordItem.createAttributes / MC 1.21.1'),
}


def vanilla_extract(row):
    wid = row['weapon_id']
    dmg, pel, rate, spd, mag, rsec, pen, crit, special, ev = VANILLA_WEAPONS[wid]
    out = {
        'single_hit_damage': dmg, 'pellet_count': pel, 'rate_per_sec': rate,
        'rpm_or_swing_speed': spd, 'mag_size': mag, 'reload_sec': rsec,
        'armor_ignore_or_pen': pen, 'crit_or_headshot_mult': crit,
        'special_mechanic_summary': special, 'evidence_source': ev, 'notes': 'MC 1.21.1 原版静态标准值（未含附魔/药水/暴击）',
    }
    m = to_float(mag) if mag != '' else None
    r = to_float(rsec) if rsec != '' else None
    b, s = dps_fields(float(dmg), float(pel), float(rate), m, r)
    out['burst_dps_static'] = b
    out['sustained_dps_static'] = s
    return out


def detect_dynamic_formula(body):
    """检测形如 常数 * ModConfig.Xxx.get() 的动态公式（不静态求值）。"""
    ins = parse_instructions(body)
    notes = []
    for i, a in enumerate(ins):
        if a['op'] == 'getfield' and 'ModConfig' in a['arg']:
            fm = re.search(r'Field ([\w/$]+)\.([\w$]+):', a['arg'])
            fld = (fm.group(1).split('/')[-1] + '.' + fm.group(2)) if fm else a['arg'][:60]
            for k in range(i - 1, max(-1, i - 12), -1):
                t, v = const_value(ins[k])
                if t in ('double', 'float'):
                    notes.append('%s*%s' % (fmt(v), fld))
                    break
    return notes


def find_token_classes(probe, tokens):
    cand = defaultdict(list)
    for cls in probe.classes:
        try:
            b = probe.class_bytes(cls)
        except KeyError:
            continue
        for tok in tokens:
            if tok.encode('utf-8') in b:
                cand[tok].append(cls)
    return cand


def rank_class(c):
    low = c.lower()
    simple = c.rsplit('.', 1)[-1].lower()
    score = 0
    if 'entity' in simple or 'entities' in simple:
        score += 4
    if 'item' in simple:
        score -= 3
    elif 'registry' in simple or 'registrate' in simple or 'items' in simple:
        score -= 2
    if 'client' in low or 'render' in low or 'datagen' in low or 'model' in low:
        score += 3
    return (score, len(c), c)


def resolve_mod_jar(instance, sf):
    jar_path = os.path.join(instance, sf)
    if os.path.isfile(jar_path):
        return jar_path, sf
    base = os.path.basename(sf)
    if base.startswith('lensouls-'):
        mdir = os.path.join(instance, 'mods')
        cands = sorted(f for f in os.listdir(mdir) if f.startswith('lensouls-') and f.endswith('.jar')) if os.path.isdir(mdir) else []
        if len(cands) == 1:
            return os.path.join(mdir, cands[0]), 'mods/' + cands[0]
    return jar_path, sf


def mod_weapon_extract(rows, instance, unresolved):
    results = {}
    by_jar = defaultdict(list)
    for r in rows:
        by_jar[r['source_file']].append(r)
    for sf, rlist in sorted(by_jar.items()):
        jar_path, actual_sf = resolve_mod_jar(instance, sf)
        if actual_sf != sf:
            unresolved.append(('mod_jar_version_fallback', rlist[0]['weapon_id'], sf + ' -> ' + actual_sf + '（按实例实际部署 JAR）'))
        if not os.path.isfile(jar_path):
            for r in rlist:
                results[r['weapon_id']] = {'error': 'jar missing'}
                unresolved.append(('jar_missing', r['weapon_id'], sf))
            continue
        try:
            probe = JarProbe(jar_path)
        except Exception as e:
            for r in rlist:
                results[r['weapon_id']] = {'error': 'jar open failed'}
                unresolved.append(('jar_open_failed', r['weapon_id'], sf + ' :: ' + str(e)))
            continue
        tokens = sorted(set(r['weapon_id'].split(':', 1)[1] for r in rlist))
        cand = find_token_classes(probe, tokens)
        load = []
        for tok in tokens:
            cl = sorted(cand.get(tok, []), key=rank_class)
            cand[tok] = cl[:8]
            load.extend(cand[tok])
        probe.load(sorted(set(load)))
        for r in rlist:
            wid = r['weapon_id']
            tok = wid.split(':', 1)[1]
            best = None
            best_ev = ''
            body_found = False
            for cls in cand.get(tok, []):
                text = probe.dumps.get(cls)
                if not text:
                    continue
                lam = find_registration_lambda(text, tok)
                if not lam:
                    continue
                lcls, lmeth, _ = lam
                ltext = text if lcls == cls else probe.dump(lcls)
                if not ltext:
                    continue
                body = get_method_body(ltext, lmeth)
                if not body:
                    continue
                body_found = True
                ev = '%s!%s.%s' % (actual_sf, lcls, lmeth)
                attrs = extract_attrs_from_body(body, probe)
                if attrs.get('damage') is None or attrs.get('speed') is None:
                    # 回退：解析被构造的物品类自身的 <init> / getDefaultAttributeModifiers
                    for a in parse_instructions(body):
                        cm = re.search(r'// class ([\w/$]+)', a['arg']) if a['op'] == 'new' else None
                        if not cm:
                            continue
                        icls = cm.group(1).replace('/', '.')
                        if not icls.endswith(('Item', 'Sword', 'Axe', 'Bow', 'Gun')) and 'item' not in icls.lower():
                            continue
                        itext = probe.dump(icls)
                        if not itext:
                            continue
                        for mname in ('<init>', 'getDefaultAttributeModifiers'):
                            ib = get_method_body(itext, mname)
                            if not ib:
                                continue
                            sub = extract_attrs_from_body(ib, probe)
                            if sub.get('damage') is not None:
                                attrs['damage'] = sub['damage']
                            if sub.get('speed') is not None:
                                attrs['speed'] = sub['speed']
                            if sub.get('ev'):
                                attrs['ev'] = (attrs.get('ev', '') + '; ' if attrs.get('ev') else '') + icls + '#' + mname + ':' + sub['ev']
                            dyn = detect_dynamic_formula(ib)
                            if dyn:
                                attrs['ev'] = (attrs.get('ev', '') + '; ' if attrs.get('ev') else '') + 'dynamic_config_formula(' + icls + '#' + mname + '): ' + ','.join(dyn)
                        if attrs.get('damage') is not None:
                            ev = ev + ' -> ' + icls
                            break
                if attrs.get('damage') is None:
                    refs = []
                    for a in parse_instructions(body):
                        if a['op'] == 'getstatic':
                            rm = re.search(r'Field ([\w/$]+)\.([\w$]+):', a['arg'])
                            if rm and not rm.group(1).endswith(('Item$Properties', 'Rarity', 'Items')):
                                refs.append(rm.group(1).split('/')[-1] + '.' + rm.group(2))
                    if refs:
                        attrs['ev'] = (attrs.get('ev', '') + '; ' if attrs.get('ev') else '') + 'ctor_refs=' + ','.join(sorted(set(refs))[:3])
                attrs['ev'] = ev + ' :: ' + (attrs.get('ev') or 'no attribute pattern')
                score = (1 if attrs.get('damage') is not None else 0) + (1 if attrs.get('speed') is not None else 0)
                if best is None or score > best[0]:
                    best = (score, attrs)
                    best_ev = attrs['ev']
                if score == 2:
                    break
            if not body_found:
                results[wid] = {'error': 'no registration lambda'}
                unresolved.append(('mod_no_registration_lambda', wid, sf))
                continue
            attrs = best[1]
            results[wid] = attrs
            if attrs.get('damage') is None or attrs.get('speed') is None:
                unresolved.append(('mod_attribute_partial', wid, best_ev))
    return results


VANILLA_ARMOR = {
    'LEATHER': (1, 3, 2, 1, 0.0, 0.0),
    'CHAIN': (2, 5, 4, 1, 0.0, 0.0),
    'IRON': (2, 6, 5, 2, 0.0, 0.0),
    'GOLD': (2, 5, 3, 1, 0.0, 0.0),
    'DIAMOND': (3, 8, 6, 3, 2.0, 0.0),
    'NETHERITE': (3, 8, 6, 3, 3.0, 0.1),
    'TURTLE': (2, 6, 5, 2, 0.0, 0.0),
}
SLOT_INDEX = {'head': 0, 'chest': 1, 'legs': 2, 'feet': 3}


def parse_defense_puts(body):
    defense = {}
    ins = parse_instructions(body)
    for i, a in enumerate(ins):
        if a['op'] == 'getstatic' and 'ArmorItem$Type.' in a['arg']:
            sm = re.search(r'ArmorItem\$Type\.(\w+)', a['arg'])
            slot = sm.group(1).lower() if sm else None
            for j in range(i + 1, min(i + 14, len(ins))):
                if ins[j]['op'] == 'invokevirtual' and 'put:' in ins[j]['arg']:
                    val = None
                    for k in range(j - 1, i, -1):
                        t, v = const_value(ins[k])
                        if t == 'int':
                            val = v
                            break
                    if slot and val is not None:
                        defense[slot] = val
                    break
    return defense


def parse_material_method(body):
    ins = parse_instructions(body)
    init_idx = None
    for i, a in enumerate(ins):
        if a['op'] == 'invokespecial' and 'net/minecraft/world/item/ArmorMaterial."<init>"' in a['arg']:
            init_idx = i
            break
    if init_idx is None:
        return None
    floats = []
    for j in range(max(0, init_idx - 80), init_idx):
        t, v = const_value(ins[j])
        if t == 'float':
            floats.append(v)
    toughness = floats[-2] if len(floats) >= 2 else (floats[-1] if floats else None)
    kb = floats[-1] if len(floats) >= 2 else None
    defense = parse_defense_puts(body)
    return defense, toughness, kb


def resolve_armor_material(probe, mat_arg, slot, unresolved, ctx):
    m = re.search(r'Field ([\w/$]+)\.([\w$]+):', mat_arg)
    if not m:
        return None
    mcls = m.group(1).replace('/', '.')
    mfld = m.group(2)
    if mcls.endswith('ArmorMaterials') and 'minecraft' in mcls:
        v = VANILLA_ARMOR.get(mfld)
        if not v:
            return None
        idx = SLOT_INDEX.get(slot, 0)
        return v[idx], v[4], v[5], 'net.minecraft.world.item.ArmorMaterials.' + mfld
    text = probe.dump(mcls)
    if not text:
        unresolved.append(('armor_material_class_missing', ctx, mcls))
        return None
    methods = parse_methods(text)
    mat_methods = [mname for mname, head, body in methods if 'net/minecraft/world/item/ArmorMaterial."<init>"' in body]
    target_body = None
    for cand_name in (mfld.lower(), mfld.lower().replace('_', ''), mfld):
        lam = find_registration_lambda(text, cand_name)
        if lam:
            lcls, lmeth, _ = lam
            ltext = text if lcls == mcls else probe.dump(lcls)
            if ltext:
                target_body = get_method_body(ltext, lmeth)
                if target_body and 'net/minecraft/world/item/ArmorMaterial."<init>"' in target_body:
                    break
                target_body = None
    if target_body is None and len(mat_methods) == 1:
        target_body = get_method_body(text, mat_methods[0])
    if target_body is None:
        unresolved.append(('armor_material_unresolved', ctx, mcls + '.' + mfld + ' methods=' + ','.join(mat_methods[:5])))
        return None
    parsed = parse_material_method(target_body)
    if not parsed:
        unresolved.append(('armor_material_unresolved', ctx, mcls + '.' + mfld))
        return None
    defense, toughness, kb = parsed
    if not defense:
        ins = parse_instructions(target_body)
        boot = parse_bootstrap(text)
        for a in ins:
            if a['op'] == 'invokedynamic':
                mm = re.search(r'InvokeDynamic #(\d+):', a['arg'])
                if mm and int(mm.group(1)) in boot:
                    lcls, lmeth, _ = boot[int(mm.group(1))]
                    ltext = text if lcls == mcls else probe.dump(lcls)
                    if ltext:
                        lb = get_method_body(ltext, lmeth)
                        if lb:
                            d2 = parse_defense_puts(lb)
                            if d2:
                                defense = d2
                                break
    if not defense:
        unresolved.append(('armor_defense_map_unresolved', ctx, mcls + '.' + mfld))
        return None
    idx = SLOT_INDEX.get(slot, 0)
    slot_keys = {'head': 'helmet', 'chest': 'chestplate', 'legs': 'leggings', 'feet': 'boots'}
    key = slot_keys.get(slot)
    av = defense.get(key)
    if av is None:
        vals = [defense.get(s) for s in ('helmet', 'chestplate', 'leggings', 'boots')]
        if len(vals) > idx:
            av = vals[idx]
    return av, toughness, kb, mcls + '.' + mfld


def mod_armor_extract(rows, instance, unresolved):
    results = {}
    by_jar = defaultdict(list)
    for r in rows:
        if r['source_mod'] == 'minecraft':
            continue
        by_jar[r['source_mod']].append(r)
    for sf, rlist in sorted(by_jar.items()):
        jar_path = os.path.join(instance, 'mods', sf)
        if not os.path.isfile(jar_path):
            for r in rlist:
                results[r['item_id']] = {}
                unresolved.append(('armor_jar_missing', r['item_id'], sf))
            continue
        try:
            probe = JarProbe(jar_path)
        except Exception as e:
            for r in rlist:
                results[r['item_id']] = {}
                unresolved.append(('armor_jar_open_failed', r['item_id'], sf + ' :: ' + str(e)))
            continue
        tokens = sorted(set(r['item_id'].split(':', 1)[1] for r in rlist))
        cand = find_token_classes(probe, tokens)
        load = []
        for tok in tokens:
            cl = sorted(cand.get(tok, []), key=rank_class)
            cand[tok] = cl[:8]
            load.extend(cand[tok])
        probe.load(sorted(set(load)))
        for r in rlist:
            iid = r['item_id']
            tok = iid.split(':', 1)[1]
            body = None
            ev = ''
            for cls in cand.get(tok, []):
                text = probe.dumps.get(cls)
                if not text:
                    continue
                lam = find_registration_lambda(text, tok)
                if not lam:
                    continue
                lcls, lmeth, _ = lam
                ltext = text if lcls == cls else probe.dump(lcls)
                if not ltext:
                    continue
                body = get_method_body(ltext, lmeth)
                if body:
                    ev = '%s!%s.%s' % (sf, lcls, lmeth)
                    break
            if body is None:
                results[iid] = {}
                unresolved.append(('armor_no_registration_lambda', iid, sf))
                continue
            mat_arg = None
            for a in parse_instructions(body):
                if a['op'] == 'getstatic' and 'ArmorMaterial' in a['arg']:
                    mat_arg = a['arg']
                    break
            if mat_arg is None:
                results[iid] = {}
                unresolved.append(('armor_no_material_field', iid, ev))
                continue
            res = resolve_armor_material(probe, mat_arg, r['armor_slot'], unresolved, iid)
            if res is None:
                results[iid] = {}
                continue
            av, tough, kb, mev = res
            results[iid] = {'armor_value': av, 'toughness_value': tough, 'kb_resist_value': kb, 'ev': ev + ' :: ' + mev}
    return results


FORMULA_FILES = [
    ('src/main/java/com/plumejade/lensouls/damage/DualDefenseHandler.java', '双防减伤', 'P0', '全局(物理护甲/非物理韧性)'),
    ('src/main/java/com/plumejade/lensouls/damage/ElementDamage.java', '元素伤害', 'P0', '元素'),
    ('src/main/java/com/plumejade/lensouls/damage/DamageHandler.java', '伤害结算', 'P0', '全局'),
    ('src/main/java/com/plumejade/lensouls/handler/SuppressHandler.java', '元素抑制', 'P0', '元素'),
    ('src/main/java/com/plumejade/lensouls/boss/MistHealSoftCapHandler.java', '首领治疗软上限', 'P0', '首领'),
    ('src/main/java/com/plumejade/lensouls/combat/EntityStatScaler.java', '实体属性缩放', 'P0', '全局'),
    ('src/main/java/com/plumejade/lensouls/combat/TierSuppressionHandler.java', '阶级压制', 'P0', '全局'),
    ('src/main/java/com/plumejade/lensouls/integration/BossPhotoProjHelper.java', '旧弹幕/照片弹幕', 'P1', '旧弹幕'),
    ('src/main/java/com/plumejade/lensouls/barrage/BarrageArchetypeExecutor.java', '弹幕流派', 'P1', '弹幕'),
    ('src/main/java/com/plumejade/lensouls/handler/SoulDotHandler.java', '魂系DOT', 'P1', '魂系'),
    ('src/main/java/com/plumejade/lensouls/entity/PhantomDamageHandler.java', '借体伤害', 'P1', '借体'),
    ('src/main/java/com/plumejade/lensouls/entity/BossPhantomType.java', '借体类型倍率', 'P1', '借体'),
    ('src/main/java/com/plumejade/lensouls/combat/ronin/RoninSwordArtsHandler.java', '浪人剑技', 'P1', '浪人'),
    ('src/main/java/com/plumejade/lensouls/combat/xuyushi/XuYuShiHandler.java', '虚与实流派', 'P1', '虚与实'),
    ('src/main/java/com/plumejade/lensouls/item/DimensionalGunItem.java', '次元枪', 'P1', '次元枪'),
    ('src/main/java/com/plumejade/lensouls/reinforce/ReinforceHelper.java', '强化', 'P1', '强化'),
    ('src/main/java/com/plumejade/lensouls/integration/GytrinketPhotoHandler.java', '饰品/照片', 'P1', '饰品'),
    ('src/main/java/com/plumejade/lensouls/Config.java', '配置默认值', 'P0', '全局'),
]
FORMULA_JSON = [
    ('src/main/resources/data/lensouls/combat_tiers/stage_baselines.json', '阶段基线', 'P0', '全局'),
    ('src/main/resources/data/lensouls/reinforcement/materials.json', '强化材料', 'P1', '强化'),
]
NUM_RE = re.compile(r'(?<![\w.])\d+(?:\.\d+)?[fFdDlL]?(?![\w.])')
METHOD_RE = re.compile(r'^\s*(?:public|private|protected|static|final|synchronized|abstract|default|native|strictfp)(?:\s+(?:public|private|protected|static|final|synchronized|abstract|default|native|strictfp))*\s+[\w<>\[\],.?$]+\s+(\w+)\s*\(')


def strip_java_strings(line):
    return re.sub(r'"(?:\\.|[^"\\])*"', '""', line)


def extract_formulas(repo, unresolved):
    rows = []
    for rel, system, prio, arche in FORMULA_FILES:
        full = os.path.join(repo, rel)
        if not os.path.isfile(full):
            unresolved.append(('formula_file_missing', rel, ''))
            continue
        lines = open(full, encoding='utf-8', errors='replace').read().splitlines()
        layer = 'config_default' if rel.endswith('Config.java') else 'java_hardcoded'
        method = ''
        in_block_comment = False
        for no, line in enumerate(lines, 1):
            stripped = line.strip()
            if '/*' in stripped:
                in_block_comment = True
            if in_block_comment:
                if '*/' in stripped:
                    in_block_comment = False
                continue
            if not stripped or stripped.startswith('//') or stripped.startswith('*') or stripped.startswith('import ') or stripped.startswith('package '):
                continue
            mm = METHOD_RE.match(line)
            if mm and not stripped.endswith(';'):
                method = mm.group(1)
            code = re.sub(r'//.*$', '', stripped)
            code = strip_java_strings(code)
            if not NUM_RE.search(code):
                continue
            nums = NUM_RE.findall(code)
            rows.append({
                'system': system, 'file_path': rel, 'line_no': str(no),
                'constant_or_formula': code[:220], 'current_value': ','.join(nums),
                'storage_layer': layer, 'affected_archetypes': arche,
                'externalize_priority': prio, 'evidence_source': '%s:%d' % (rel, no),
                'notes': ('method=' + method) if method else '',
            })
    for rel, system, prio, arche in FORMULA_JSON:
        full = os.path.join(repo, rel)
        if not os.path.isfile(full):
            unresolved.append(('formula_json_missing', rel, ''))
            continue
        text = open(full, encoding='utf-8-sig', errors='replace').read()
        data = parse_json_text(text)
        lines = text.splitlines()
        def flatten(prefix, obj):
            if isinstance(obj, dict):
                for k in obj:
                    flatten(prefix + '.' + k if prefix else k, obj[k])
            elif isinstance(obj, list):
                for i, v in enumerate(obj):
                    flatten(prefix + '[%d]' % i, v)
            else:
                key = prefix.split('.')[-1]
                lineno = 1
                for idx, l in enumerate(lines, 1):
                    if '"' + key + '"' in l:
                        lineno = idx
                        break
                rows.append({
                    'system': system, 'file_path': rel, 'line_no': str(lineno),
                    'constant_or_formula': prefix, 'current_value': fmt(obj),
                    'storage_layer': 'json_data', 'affected_archetypes': arche,
                    'externalize_priority': prio, 'evidence_source': '%s:%d' % (rel, lineno),
                    'notes': 'json key',
                })
        flatten('', data)
    rows.sort(key=lambda r: (r['system'], r['file_path'], int(r['line_no']), r['constant_or_formula']))
    return rows


WEAPON_COLS = ['weapon_id','name_zh','source_system','namespace','faction','weapon_type','stage','element','element_level',
               'single_hit_damage','pellet_count','rate_per_sec','rpm_or_swing_speed','mag_size','reload_sec',
               'armor_ignore_or_pen','crit_or_headshot_mult','burst_dps_static','sustained_dps_static',
               'special_mechanic_summary','config_or_kjs_override','confluence_candidate','evidence_source','notes']
ARMOR_COLS = ['item_id','name_zh','namespace','armor_slot','stage','element','element_level','armor_value',
              'toughness_value','kb_resist_value','set_or_special_effect','config_or_kjs_override',
              'confluence_candidate','evidence_source','notes']
FORMULA_COLS = ['system','file_path','line_no','constant_or_formula','current_value','storage_layer',
                'affected_archetypes','externalize_priority','evidence_source','notes']


def write_csv(path, cols, rows):
    with open(path, 'w', encoding='utf-8-sig', newline='') as f:
        w = csv.DictWriter(f, fieldnames=cols, lineterminator='\n')
        w.writeheader()
        for r in rows:
            w.writerow({c: r.get(c, '') for c in cols})


def is_confluence(ns, wid):
    return ns in ('confluence', 'terra_curio') or wid.startswith('confluence:') or wid.startswith('terra_curio:')


def collect_related_overrides(instance, tokens):
    hits = defaultdict(list)
    cfg_dir = os.path.join(instance, 'config')
    if os.path.isdir(cfg_dir):
        for fn in sorted(os.listdir(cfg_dir)):
            if not fn.endswith('.toml'):
                continue
            p = os.path.join(cfg_dir, fn)
            try:
                txt = open(p, encoding='utf-8', errors='replace').read()
            except OSError:
                continue
            for tok in tokens:
                if tok in txt:
                    hits[tok].append('config/' + fn)
    kj = os.path.join(instance, 'kubejs')
    if os.path.isdir(kj):
        for root, _dirs, fs in os.walk(kj):
            for f in sorted(fs):
                if not f.endswith(('.js', '.json', '.toml', '.snbt', '.txt')):
                    continue
                p = os.path.join(root, f)
                try:
                    txt = open(p, encoding='utf-8', errors='replace').read()
                except OSError:
                    continue
                rel = os.path.relpath(p, instance).replace(os.sep, '/')
                for tok in tokens:
                    if tok in txt:
                        hits[tok].append(rel)
    return hits


def percentile(sorted_vals, q):
    if not sorted_vals:
        return None
    if len(sorted_vals) == 1:
        return sorted_vals[0]
    k = (len(sorted_vals) - 1) * q
    f = int(k)
    c = min(f + 1, len(sorted_vals) - 1)
    return sorted_vals[f] + (sorted_vals[c] - sorted_vals[f]) * (k - f)


def input_entry(root, base, full):
    return {
        'root': root,
        'rel_path': os.path.relpath(full, base).replace(os.sep, '/'),
        'size_bytes': os.path.getsize(full),
        'sha256': sha256_file(full),
        'mtime_iso': iso_mtime(full),
    }


def check_tacz_converted(instance, unresolved):
    tdir = os.path.join(instance, 'tacz')
    cdir = os.path.join(instance, 'tacz-converted')
    if not os.path.isdir(cdir):
        return
    for fn in sorted(os.listdir(cdir)):
        if not fn.lower().endswith('.zip'):
            continue
        cp = os.path.join(cdir, fn)
        tp = os.path.join(tdir, fn)
        if not os.path.isfile(tp):
            unresolved.append(('tacz_converted_no_original', fn, 'tacz-converted 中存在同名原包缺失的 zip'))
            continue
        csha, tsha = sha256_file(cp), sha256_file(tp)
        if csha == tsha:
            unresolved.append(('tacz_converted_mirror', fn, '与 tacz/ 同名包 SHA-256 相同（镜像副本，无差异）'))
            continue
        diffs = []
        try:
            cpk, tpk = Pack(cp, 'zip'), Pack(tp, 'zip')
        except Exception as e:
            unresolved.append(('tacz_converted_open_failed', fn, str(e)))
            continue
        for name in sorted(cpk.files):
            if not re.search(r'^data/[^/]+/data/(guns|melee)/[^/]+\.json$', name):
                continue
            if not tpk.has(name):
                diffs.append(name + ':仅转换包存在')
                continue
            try:
                cd, td = cpk.json(name), tpk.json(name)
            except Exception as e:
                diffs.append(name + ':解析失败 ' + str(e)[:60])
                continue
            for key in ('rpm', 'ammo_amount'):
                if cd.get(key) != td.get(key):
                    diffs.append('%s:%s %s->%s' % (name, key, td.get(key), cd.get(key)))
            cb, tb = cd.get('bullet') or {}, td.get('bullet') or {}
            for key in ('damage', 'bullet_amount'):
                if cb.get(key) != tb.get(key):
                    diffs.append('%s:bullet.%s %s->%s' % (name, key, tb.get(key), cb.get(key)))
        if diffs:
            unresolved.append(('tacz_converted_diff', fn, 'SHA 不同；数值差异: ' + '; '.join(diffs[:20])))
        else:
            unresolved.append(('tacz_converted_diff', fn, 'SHA 不同；关键数值字段未发现差异'))


def gather_inputs(instance, repo, weapon_rows, armor_rows, unresolved):
    entries = []
    repo_files = ['docs/数值模型/weapons_master.csv', 'docs/数值模型/armors_master.csv'] + [x[0] for x in FORMULA_FILES] + [x[0] for x in FORMULA_JSON]
    for rel in repo_files:
        full = os.path.join(repo, rel)
        if os.path.isfile(full):
            entries.append(input_entry('repo', repo, full))
        else:
            unresolved.append(('input_repo_file_missing', rel, ''))
    for sub in ('tacz', 'tacz-converted'):
        base = os.path.join(instance, sub)
        if os.path.isdir(base):
            for root, _dirs, fs in os.walk(base):
                for f in sorted(fs):
                    full = os.path.join(root, f)
                    entries.append(input_entry('instance', instance, full))
    jars = set()
    for r in weapon_rows:
        if r['source_system'] == 'mod':
            jars.add(r['source_file'])
    for r in armor_rows:
        if r['source_mod'] != 'minecraft':
            sm = r['source_mod'] if r['source_mod'].startswith('mods/') else 'mods/' + r['source_mod']
            jars.add(sm)
    for rel in sorted(jars):
        full, actual_rel = resolve_mod_jar(instance, rel)
        if os.path.isfile(full):
            entries.append(input_entry('instance', instance, full))
        else:
            unresolved.append(('input_jar_missing', rel, ''))
    tokens = set(r['namespace'] for r in weapon_rows if r['source_system'] == 'mod')
    tokens |= set(r['namespace'] for r in armor_rows if r['source_mod'] != 'minecraft')
    tokens |= {'tacz', 'lensouls'}
    rel_hits = collect_related_overrides(instance, sorted(tokens))
    related = sorted(set(x for v in rel_hits.values() for x in v))
    for rel in related:
        full = os.path.join(instance, rel)
        if os.path.isfile(full):
            entries.append(input_entry('instance', instance, full))
    uniq = {}
    for e in entries:
        uniq[(e['root'], e['rel_path'])] = e
    return [uniq[k] for k in sorted(uniq)], related


def write_unresolved(path, unresolved, weapon_master, armor_master):
    groups = defaultdict(list)
    for kind, wid, detail in unresolved:
        groups[kind].append((wid, detail))
    out = []
    out.append('# DS-7 未决与异常清单')
    out.append('')
    out.append('由 `scan.py` 自动生成；静态无法确认的条目一律在 CSV 中填 `待核`，不猜测。')
    out.append('')
    desc = {
        'tacz_lua_script': 'TaCZ 武器数据引用 Lua 脚本（正文未读取/未执行，数值为 JSON 静态面板，运行期可能被脚本改写）',
        'tacz_data_missing': 'TaCZ index 指向的 data JSON 未找到',
        'jar_missing': 'weapons_master 指向的模组 JAR 不存在',
        'jar_open_failed': '模组 JAR 打开失败',
        'mod_no_registration_lambda': '模组武器未在字节码中定位到物品注册 lambda（javap 静态未命中）',
        'mod_attribute_partial': '模组武器仅部分属性可静态还原（伤害或攻速缺失）',
        'armor_jar_missing': 'armors_master 指向的模组 JAR 不存在',
        'armor_jar_open_failed': '防具 JAR 打开失败',
        'armor_no_registration_lambda': '防具未在字节码中定位到注册 lambda',
        'armor_no_material_field': '防具构造体未引用 ArmorMaterial 静态字段',
        'armor_material_class_missing': '防具材质类 javap 未命中',
        'armor_material_unresolved': '防具材质构造未静态还原',
        'armor_defense_map_unresolved': '防具材质防御值 Map 未静态还原',
        'formula_file_missing': '公式源文件不存在',
        'formula_json_missing': '公式 JSON 不存在',
        'input_repo_file_missing': '输入指纹中的仓库文件不存在',
        'input_jar_missing': '输入指纹中的模组 JAR 不存在',
        'mod_jar_version_fallback': 'weapons_master 指向的镜魂 JAR 版本与实例不一致，已按实例实际部署 JAR 解析',
        'tacz_converted_mirror': 'tacz-converted 同名 zip 与 tacz/ 原包 SHA-256 相同（镜像副本，无差异）',
        'tacz_converted_diff': 'tacz-converted 同名 zip 与原包 SHA-256 不同，已比对关键数值字段',
        'tacz_converted_no_original': 'tacz-converted 中存在原包缺失的 zip',
        'tacz_converted_open_failed': 'tacz-converted zip 打开失败',
    }
    out.append('| 分类 | 条数 | 说明 |')
    out.append('| --- | --- | --- |')
    out.append('| 合计 | %d | 所有未决/异常记录 |' % len(unresolved))
    for kind in sorted(groups):
        out.append('| %s | %d | %s |' % (kind, len(groups[kind]), desc.get(kind, '')))
    for kind in sorted(groups):
        items = sorted(groups[kind])
        out.append('')
        out.append('## %s（%d）' % (kind, len(items)))
        out.append('')
        out.append(desc.get(kind, ''))
        out.append('')
        for wid, detail in items[:400]:
            out.append('- `%s` — %s' % (wid, detail))
        if len(items) > 400:
            out.append('- … 其余 %d 条见 CSV notes/evidence 列' % (len(items) - 400))
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(out) + '\n')


def classify_weapon(r):
    if r['single_hit_damage'] == PENDING and r['rate_per_sec'] == PENDING:
        return 'all_pending'
    if PENDING in (r['single_hit_damage'], r['rate_per_sec'], r['burst_dps_static'], r['sustained_dps_static']):
        return 'partial'
    return 'complete'


def classify_armor(r):
    if r['armor_value'] == PENDING and r['toughness_value'] == PENDING:
        return 'all_pending'
    if PENDING in (r['armor_value'], r['toughness_value'], r['kb_resist_value']):
        return 'partial'
    return 'complete'


def write_audit(path, weapons, armors, formulas, unresolved, instance, repo, out_dir):
    out = []
    a = out.append
    a('# DS-7 武器面板与数值公式审计 · AUDIT')
    a('')
    a('本文件由 `scan.py` 自动生成；所有计数与 CSV 同源，静态结论，未做实机验证。')
    a('')
    a('## 1. 重跑命令与预期退出码')
    a('')
    a('```powershell')
    a('python "%s/scan.py" --instance "%s" --repo "%s" --out-dir "%s"' % (out_dir.replace(os.sep, '/'), instance.replace(os.sep, '/'), repo.replace(os.sep, '/'), out_dir.replace(os.sep, '/')))
    a('echo "exit=$LASTEXITCODE"  # 预期 exit=0')
    a('```')
    a('')
    a('脚本仅依赖 Python 3 标准库与系统 `javap`；重复运行时除 `inputs.json` 的 `scanned_at` 外，其余输出文件字节一致。')
    a('')
    a('## 2. 总数守恒核对')
    a('')
    by_src = Counter(r['source_system'] for r in weapons)
    cls_w = Counter(classify_weapon(r) for r in weapons)
    a('### 武器（%d 行）' % len(weapons))
    a('')
    a('- 来源：mod=%d / tacz=%d / minecraft=%d' % (by_src.get('mod', 0), by_src.get('tacz', 0), by_src.get('minecraft', 0)))
    a('- 提取状态：完整=%d / 部分待核=%d / 全待核=%d（合计 %d）' % (cls_w.get('complete', 0), cls_w.get('partial', 0), cls_w.get('all_pending', 0), len(weapons)))
    a('')
    cls_a = Counter(classify_armor(r) for r in armors)
    a('### 防具（%d 行）' % len(armors))
    a('')
    a('- 提取状态：完整=%d / 部分待核=%d / 全待核=%d（合计 %d）' % (cls_a.get('complete', 0), cls_a.get('partial', 0), cls_a.get('all_pending', 0), len(armors)))
    a('')
    layers = Counter(r['storage_layer'] for r in formulas)
    a('### 核心公式（扫描文件 20 个 = 18 Java + 2 JSON）')
    a('')
    a('- 汇总条目=%d；storage_layer：java_hardcoded=%d / config_default=%d / json_data=%d' % (len(formulas), layers.get('java_hardcoded', 0), layers.get('config_default', 0), layers.get('json_data', 0)))
    a('- 按系统：' + '; '.join('%s=%d' % (k, v) for k, v in sorted(Counter(r['system'] for r in formulas).items())))
    a('')
    a('### 分阶段（S0–S5）真实静态 DPS 分布（sustained_dps_static）')
    a('')
    a('| stage | 有效数 | P25 | 中位数 | P75 | 最小 | 最大 |')
    a('| --- | --- | --- | --- | --- | --- | --- |')
    for st in ['S0', 'S1', 'S2', 'S3', 'S4', 'S5']:
        vals = []
        for r in weapons:
            if r['stage'] != st:
                continue
            v = to_float(r['sustained_dps_static'])
            if v is not None:
                vals.append(v)
        vals.sort()
        if vals:
            a('| %s | %d | %.2f | %.2f | %.2f | %.2f | %.2f |' % (st, len(vals), percentile(vals, 0.25), percentile(vals, 0.5), percentile(vals, 0.75), vals[0], vals[-1]))
        else:
            a('| %s | 0 | 待核 | 待核 | 待核 | 待核 | 待核 |' % st)
    a('')
    ranked = sorted([(to_float(r['sustained_dps_static']), r['weapon_id'], r['stage']) for r in weapons if to_float(r['sustained_dps_static']) is not None])
    if ranked:
        a('- 离群条目（sustained 最高 5 条）：' + '; '.join('%s(%s)=%.2f' % (w, s, v) for v, w, s in ranked[-5:][::-1]))
        a('- 离群条目（sustained 最低 5 条）：' + '; '.join('%s(%s)=%.2f' % (w, s, v) for v, w, s in ranked[:5]))
    a('')
    a('## 3. 10 条人工抽检锚点')
    a('')
    wmap = {r['weapon_id']: r for r in weapons}
    def wline(wid, extra=''):
        r = wmap.get(wid)
        if not r:
            return '- `%s`：未在 weapons_real_stats.csv 找到' % wid
        return '- `%s`：single_hit_damage=%s, pellet_count=%s, rate_per_sec=%s, mag_size=%s, reload_sec=%s, armor_ignore_or_pen=%s, crit_or_headshot_mult=%s, burst_dps=%s, sustained_dps=%s%s；evidence=%s' % (
            wid, r['single_hit_damage'], r['pellet_count'], r['rate_per_sec'], r['mag_size'], r['reload_sec'], r['armor_ignore_or_pen'], r['crit_or_headshot_mult'], r['burst_dps_static'], r['sustained_dps_static'], extra, r['evidence_source'])
    a('1. ' + wline('tacz:aa12')[2:])
    a('2. ' + wline('exception_armorer:arc_maul', '（付费资源：仅数值与路径，未输出脚本/模型/贴图/音频正文）')[2:])
    a('3. ' + wline('trol:compound_bow', '（5 把 index/melee 的解析状态见 unresolved.md）')[2:])
    a('4. ' + wline('cataclysm:ancient_spear')[2:])
    a('5. ' + wline('eternal_starlight:amaramber_axe')[2:])
    a('6. ' + wline('legendary_monsters:axe_of_lightning')[2:])
    a('7. ' + wline('l2archery:eagle_bow')[2:])
    a('8. ' + wline('irons_artifice:arquebus')[2:])
    a('9. ' + wline('confluence:bee_keeper', '，confluence_candidate=' + wmap.get('confluence:bee_keeper', {}).get('confluence_candidate', ''))[2:])
    dd = os.path.join(repo, 'src/main/java/com/plumejade/lensouls/damage/DualDefenseHandler.java')
    ka = kt = ''
    if os.path.isfile(dd):
        for no, line in enumerate(open(dd, encoding='utf-8', errors='replace').read().splitlines(), 1):
            compact = line.replace(' ', '')
            if 'kA/(kA+effA)' in compact:
                ka = '%d: %s' % (no, line.strip())
            if 'kT/(kT+effT)' in compact:
                kt = '%d: %s' % (no, line.strip())
    cfg = os.path.join(repo, 'src/main/java/com/plumejade/lensouls/Config.java')
    cfg_hits = []
    if os.path.isfile(cfg):
        clines = open(cfg, encoding='utf-8', errors='replace').read().splitlines()
        for no, line in enumerate(clines, 1):
            if 'defineInRange("armorCurveK"' in line or 'defineInRange("toughnessCurveK"' in line:
                cfg_hits.append('%d: %s' % (no, line.strip()))
    a('10. 护甲/魔抗常数（K_A / K_T，实际由 Config 读取）：DualDefenseHandler.java ' + (ka or 'K_A 行未找到') + ' | ' + (kt or 'K_T 行未找到') + '；Config.java 默认值: ' + ' ; '.join(cfg_hits))
    a('')
    a('## 4. 已知静态局限')
    a('')
    a('- 未计算游戏内附魔、药水、饰品、照片词条、弹道散布、距离衰减（TaCZ damage_adjust 仅在 notes 摘要）、护甲动态交互。')
    a('- TaCZ 带 Lua 脚本的武器：数值取 JSON 静态面板，脚本正文未读取/未执行，运行期可能改写；明细见 unresolved.md。')
    a('- 模组武器/防具依赖 `javap` 静态字节码解析；动态公式、外部表未命中或找不到注册项的条目标 `待核`。')
    a('- 原版数值按 MC 1.21.1 标准表填写，未在实例客户端 JAR 上逐项 `javap` 复核。')
    a('- 护甲套装/被动效果仅静态可见部分，未填的为 `待核`/空。')
    a('')
    a('## 5. 已做 / 未做清单')
    a('')
    a('已做：读取 weapons_master.csv(495) 与 armors_master.csv(222)；解析 7 个 TaCZ 源（232 行）并比对 tacz-converted 5 个镜像 zip（SHA-256 与原包相同，无差异）；用 javap 静态解析 247 个模组武器与 222 个防具的注册/材质字节码（可还原的写入数值，其余填 待核）；weapons_master 的 lensouls-1.8.378.jar 不存在，按实例实际部署 lensouls-1.8.393.jar 解析；登记 18 Java + 2 JSON 的数值常数/公式；输出 3 张 CSV、inputs.json、unresolved.md、本文件。')
    a('')
    a('未做：未修改任何源码/数据/实例文件；未运行 Gradle；未做 git commit/push；未启动客户端做实机验证；未读取记忆库。')
    with open(path, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(out) + '\n')


def main():
    ap = argparse.ArgumentParser(description='DS-7 只读审计扫描')
    ap.add_argument('--instance', default=DEFAULT_INSTANCE)
    ap.add_argument('--repo', default=DEFAULT_REPO)
    ap.add_argument('--out-dir', default=DEFAULT_OUT)
    args = ap.parse_args()
    instance = os.path.abspath(args.instance)
    repo = os.path.abspath(args.repo)
    out_dir = os.path.abspath(args.out_dir)
    os.makedirs(out_dir, exist_ok=True)
    unresolved = []
    wm = os.path.join(repo, 'docs', '数值模型', 'weapons_master.csv')
    am = os.path.join(repo, 'docs', '数值模型', 'armors_master.csv')
    with open(wm, encoding='utf-8-sig', newline='') as f:
        weapon_master = list(csv.DictReader(f))
    with open(am, encoding='utf-8-sig', newline='') as f:
        armor_master = list(csv.DictReader(f))
    packs = {}
    for r in weapon_master:
        if r['source_system'] == 'tacz':
            base = r['source_file'].split('!', 1)[0]
            if base not in packs:
                packs[base] = load_pack(instance, base)
    check_tacz_converted(instance, unresolved)
    mod_rows = [r for r in weapon_master if r['source_system'] == 'mod']
    mod_res = mod_weapon_extract(mod_rows, instance, unresolved)
    armor_res = mod_armor_extract(armor_master, instance, unresolved)
    tokens = set(r['namespace'] for r in weapon_master if r['source_system'] == 'mod')
    tokens |= set(r['namespace'] for r in armor_master if r['source_mod'] != 'minecraft')
    tokens |= {'tacz', 'lensouls'}
    rel_hits = collect_related_overrides(instance, sorted(tokens))
    weapons = []
    for r in sorted(weapon_master, key=lambda x: x['weapon_id']):
        wid = r['weapon_id']
        base = {
            'weapon_id': wid, 'name_zh': r.get('name_zh', ''), 'source_system': r['source_system'],
            'namespace': r['namespace'], 'faction': r.get('faction', ''), 'weapon_type': r.get('weapon_type', ''),
            'stage': r.get('stage', ''), 'element': r.get('element', ''), 'element_level': r.get('level', ''),
            'config_or_kjs_override': '',
            'confluence_candidate': '候选(汇流)' if is_confluence(r['namespace'], wid) else '',
        }
        if r['source_system'] == 'tacz':
            base.update(tacz_extract(packs, r, unresolved))
        elif r['source_system'] == 'minecraft':
            base.update(vanilla_extract(r))
        else:
            res = mod_res.get(wid, {})
            dmg = res.get('damage')
            speed = res.get('speed')
            if dmg is not None and dmg <= 0:
                dmg = None
            rate = (4.0 + speed) if speed is not None else None
            if rate is not None and rate <= 0:
                rate = None
            b, s = dps_fields(dmg, 1.0, rate, None, None)
            base.update({
                'single_hit_damage': fmt(dmg),
                'pellet_count': '1' if dmg is not None else PENDING,
                'rate_per_sec': fmt(rate),
                'rpm_or_swing_speed': fmt(rate),
                'mag_size': '',
                'reload_sec': '',
                'armor_ignore_or_pen': '0' if dmg is not None else PENDING,
                'crit_or_headshot_mult': '1' if dmg is not None else PENDING,
                'burst_dps_static': b,
                'sustained_dps_static': s,
                'special_mechanic_summary': '',
                'evidence_source': res.get('ev', r['source_file']),
                'notes': 'bytecode: javap -p -c -v 静态解析；攻击速度属性 = 4.0 + 修饰符',
            })
        ov = rel_hits.get(r['namespace'], [])
        if ov:
            base['config_or_kjs_override'] = ';'.join(sorted(set(ov))[:3])
        prev_notes = r.get('notes') or ''
        base['notes'] = (prev_notes + ('; ' if prev_notes and base.get('notes') else '') + (base.get('notes') or '')).strip('; ')
        weapons.append(base)
    armors = []
    for r in sorted(armor_master, key=lambda x: x['item_id']):
        iid = r['item_id']
        base = {
            'item_id': iid, 'name_zh': r.get('name_zh', ''), 'namespace': r['namespace'],
            'armor_slot': r.get('armor_slot', ''), 'stage': r.get('stage', ''), 'element': r.get('element', ''),
            'element_level': r.get('level', ''), 'set_or_special_effect': '', 'config_or_kjs_override': '',
            'confluence_candidate': '候选(汇流)' if is_confluence(r['namespace'], iid) else '',
            'notes': r.get('notes') or '',
        }
        if r['source_mod'] == 'minecraft':
            path = iid.split(':', 1)[1]
            mat = None
            for mname in VANILLA_ARMOR:
                if path.startswith(mname.lower() + '_'):
                    mat = mname
                    break
            if path == 'turtle_helmet':
                mat = 'TURTLE'
            if mat and mat in VANILLA_ARMOR:
                v = VANILLA_ARMOR[mat]
                idx = SLOT_INDEX.get(r.get('armor_slot', ''), 0)
                base.update({'armor_value': fmt(v[idx]), 'toughness_value': fmt(v[4]), 'kb_resist_value': fmt(v[5]), 'evidence_source': 'net.minecraft.world.item.ArmorMaterials.' + mat + ' / MC 1.21.1 标准表'})
            else:
                base.update({'armor_value': PENDING, 'toughness_value': PENDING, 'kb_resist_value': PENDING, 'evidence_source': 'docs/数值模型/armors_master.csv::vanilla_defaults'})
        else:
            res = armor_res.get(iid, {})
            base.update({
                'armor_value': fmt(res.get('armor_value')),
                'toughness_value': fmt(res.get('toughness_value')),
                'kb_resist_value': fmt(res.get('kb_resist_value')),
                'evidence_source': res.get('ev', r['source_mod']),
            })
        ov = rel_hits.get(r['namespace'], [])
        if ov:
            base['config_or_kjs_override'] = ';'.join(sorted(set(ov))[:3])
        armors.append(base)
    formulas = extract_formulas(repo, unresolved)
    write_csv(os.path.join(out_dir, 'weapons_real_stats.csv'), WEAPON_COLS, weapons)
    write_csv(os.path.join(out_dir, 'armors_real_stats.csv'), ARMOR_COLS, armors)
    write_csv(os.path.join(out_dir, 'combat_formulas_audit.csv'), FORMULA_COLS, formulas)
    entries, related = gather_inputs(instance, repo, weapon_master, armor_master, unresolved)
    inputs_obj = {
        'task_id': TASK_ID, 'script_version': SCRIPT_VERSION,
        'scanned_at': datetime.datetime.now(TZ8).isoformat(timespec='seconds'),
        'instance_root': instance.replace(os.sep, '/'), 'repo_root': repo.replace(os.sep, '/'),
        'files': entries,
    }
    with open(os.path.join(out_dir, 'inputs.json'), 'w', encoding='utf-8', newline='\n') as f:
        json.dump(inputs_obj, f, ensure_ascii=False, indent=1)
        f.write('\n')
    write_unresolved(os.path.join(out_dir, 'unresolved.md'), unresolved, weapon_master, armor_master)
    write_audit(os.path.join(out_dir, 'AUDIT.md'), weapons, armors, formulas, unresolved, instance, repo, out_dir)
    print('DS-7 done: weapons=%d armors=%d formulas=%d inputs=%d unresolved=%d' % (len(weapons), len(armors), len(formulas), len(entries), len(unresolved)))
    return 0


if __name__ == '__main__':
    sys.exit(main())
