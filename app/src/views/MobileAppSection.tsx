import './mobile-app-showcase.css';
import { useEffect, useEffectEvent, useId, useMemo, useRef, useState } from 'react';
import { encode } from 'uqr';
import { localTime } from '../../../shared/format.ts';
import { t } from '../../../shared/i18n.ts';
import { base } from '../base.ts';
import { ConfirmButton } from '../components/ConfirmButton.tsx';
import { Icon } from '../components/icons.tsx';
import { CatGlyph } from '../components/CatGlyph.tsx';
import { LoadFailed, Sheet } from '../components/overlays.tsx';
import { Cell, Group, IconButton } from '../components/ui.tsx';
import { ArrowDownToLine, ArrowUpRight, EyeOff, Undo2 } from '../components/ui-icons.tsx';
import { api } from '../store.ts';
import { copyText, run, toast } from '../toast.ts';
import { deviceName } from './Security.tsx';

export interface SyncToken {
  id: string;
  name: string;
  prefix: string;
  createdAt: string;
  lastSyncedAt?: string;
}

interface DeviceSettings {
  tokens: SyncToken[];
  appPromo: boolean;
}

type SyncTokensState = ReturnType<typeof useSyncTokens>;

export function useSyncTokens(enabled: boolean) {
  const [devices, setDevices] = useState<DeviceSettings>();
  const [failed, setFailed] = useState(false);
  const [sheet, setSheet] = useState<'pair' | 'token'>();
  const request = useRef(0);
  const load = async () => {
    const n = ++request.current;
    try {
      const v = await api<DeviceSettings | SyncToken[]>('/api/sync/tokens?view=settings');
      if (n !== request.current) return;
      // 旧服务器忽略 view，仍返回数组。
      setDevices(Array.isArray(v) ? { tokens: v, appPromo: true } : v);
      setFailed(false);
    } catch {
      if (n === request.current) setFailed(true);
    }
  };
  const removed = (id: string) => {
    // 吊销已经成功。即使后续刷新失败，也不要重新显示已断开的设备。
    setDevices((prev) => prev && { ...prev, tokens: prev.tokens.filter((item) => item.id !== id) });
    void load();
  };
  const refreshConnected = useEffectEvent(() => {
    if (devices?.tokens.length) void load();
  });
  useEffect(() => {
    if (!enabled) return;
    void load();
    window.addEventListener('focus', refreshConnected);
    return () => window.removeEventListener('focus', refreshConnected);
  }, [enabled]);
  return { devices, failed, load, removed, sheet, setSheet };
}

export type AppDock = 'top' | 'bottom' | 'hidden';

export function isAppDock(value: string): value is AppDock {
  return value === 'top' || value === 'bottom' || value === 'hidden';
}

export function appEntryPosition(apps: SyncTokensState, dock: AppDock, readonly?: boolean) {
  if (readonly) return;
  if (apps.failed || apps.devices?.tokens.length) return 'manage';
  if (apps.devices?.appPromo) return dock;
}

/** SubPulse 官方品牌图标（与 app/public/icons/logo.svg 及 Android 应用图标完全一致） */
export function CalendsAppIcon({ size = 48 }: { size?: number }) {
  const uid = useId().replace(/[^a-zA-Z0-9]/g, '');
  return (
    <span className="calends-app-ico" style={{ width: size, height: size }} aria-hidden="true">
      <svg viewBox="0 0 512 512" width={size} height={size} fill="none">
        <defs>
          <linearGradient id={`sp-bg-${uid}`} x1="48" y1="32" x2="464" y2="480" gradientUnits="userSpaceOnUse">
            <stop offset="0%" stopColor="#4F46E5" />
            <stop offset="55%" stopColor="#6366F1" />
            <stop offset="100%" stopColor="#0EA5E9" />
          </linearGradient>
          <linearGradient id={`sp-shine-${uid}`} x1="256" y1="0" x2="256" y2="260" gradientUnits="userSpaceOnUse">
            <stop offset="0%" stopColor="#FFFFFF" stopOpacity="0.24" />
            <stop offset="100%" stopColor="#FFFFFF" stopOpacity="0" />
          </linearGradient>
        </defs>
        <rect width="512" height="512" rx="116" fill={`url(#sp-bg-${uid})`} />
        <rect width="512" height="256" rx="116" fill={`url(#sp-shine-${uid})`} />
        <circle cx="256" cy="256" r="154" stroke="#FFFFFF" strokeOpacity="0.22" strokeWidth="20" />
        <path
          d="M112 268 H178 L214 176 L264 342 L308 230 L338 268 H400"
          stroke="#FFFFFF"
          strokeWidth="34"
          strokeLinecap="round"
          strokeLinejoin="round"
        />
        <circle cx="400" cy="268" r="18" fill="#38BDF8" stroke="#FFFFFF" strokeWidth="10" />
      </svg>
    </span>
  );
}

/** 官网下载页，按界面语言跳到对应语言版本；简体中文在根路径 */
export const appsPageUrl = () => 'https://github.com/judgementbutcher/SubPulse/releases';

function AppsLink() {
  return (
    <a className="btn app-download" href={appsPageUrl()} target="_blank" rel="noopener noreferrer">
      <Icon name="download" size={16} />
      <span>{t('settings.security.apps.download')}</span>
    </a>
  );
}

function ConnectDeviceButton({ apps }: { apps: SyncTokensState }) {
  return (
    <button type="button" className="btn tinted" onClick={() => apps.setSheet('pair')}>
      <CatGlyph icon="qr-code" size={16} />
      <span>{t('settings.security.apps.connectDevice')}</span>
    </button>
  );
}

export function MobileAppTopSection({ apps, onDismiss }: { apps: SyncTokensState; onDismiss: (choice: 'hidden' | 'bottom') => void }) {
  const [choosing, setChoosing] = useState(false);
  const dismissButton = useRef<HTMLButtonElement>(null);
  const pressed = useRef<HTMLButtonElement | null>(null);
  const dismiss = choosing ? t('settings.security.apps.cancel') : t('settings.security.apps.dismiss');
  const cancel = () => {
    pressed.current = null;
    setChoosing(false);
    dismissButton.current?.focus({ preventScroll: true });
  };
  // 展开后的触摸和鼠标点击必须从该按钮重新按下。键盘和辅助技术可直接激活。
  const choice = (action: 'hidden' | 'bottom' | 'cancel') => ({
    onPointerDown(event: React.PointerEvent<HTMLButtonElement>) {
      pressed.current = event.currentTarget;
    },
    onPointerCancel() {
      pressed.current = null;
    },
    onClick(event: React.MouseEvent<HTMLButtonElement>) {
      const sameButton = pressed.current === event.currentTarget;
      pressed.current = null;
      if (event.detail !== 0 && !sameButton) return;
      if (action === 'cancel') cancel();
      else onDismiss(action);
    },
  });
  return (
    <div
      className="cell app-entry"
      onKeyDown={(event) => {
        if (choosing && event.key === 'Escape') {
          event.stopPropagation();
          cancel();
        }
      }}
    >
      <div className="app-entry-brand">
        <CalendsAppIcon size={42} />
        <div>
          <strong>{t('settings.security.apps.title')}</strong>
          <span>{t('settings.security.apps.syncDescription')}</span>
        </div>
      </div>
      {!choosing && (
        <div className="app-entry-actions">
          <AppsLink />
          <ConnectDeviceButton apps={apps} />
        </div>
      )}
      <IconButton
        ref={dismissButton}
        className="app-entry-dismiss"
        aria-label={dismiss}
        title={dismiss}
        aria-expanded={choosing}
        {...(choosing ? choice('cancel') : { onClick: () => setChoosing(true) })}
      >
        {choosing ? <Undo2 size={16} /> : <Icon name="x" size={16} />}
      </IconButton>
      {choosing && (
        <div className="app-entry-actions">
          <button className="btn" type="button" {...choice('hidden')}>
            <EyeOff size={16} />
            <span>{t('settings.security.apps.hideEntry')}</span>
          </button>
          <button className="btn" type="button" {...choice('bottom')}>
            <ArrowDownToLine size={16} />
            <span>{t('settings.security.apps.moveToBottom')}</span>
          </button>
        </div>
      )}
    </div>
  );
}

function DeviceRow({ device, tz, onRemoved }: { device: SyncToken; tz: string; onRemoved: (id: string) => void }) {
  const row = useRef<HTMLDivElement>(null);
  const time = device.lastSyncedAt
    ? t('settings.security.lastSynced', { time: localTime(device.lastSyncedAt, tz) })
    : t('settings.security.addedAt', { time: localTime(device.createdAt, tz) });
  const remove = async () => {
    await api(`/api/sync/tokens/${encodeURIComponent(device.id)}`, { method: 'DELETE' });
    const el = row.current;
    if (el?.animate && !matchMedia('(prefers-reduced-motion: reduce)').matches) {
      const exit = el.animate(
        [
          { opacity: 1, height: `${el.offsetHeight}px`, overflow: 'hidden' },
          { opacity: 0, height: '0px', minHeight: '0px', paddingBlock: '0px', overflow: 'hidden' },
        ],
        { duration: 180, easing: 'ease-out', fill: 'forwards' },
      );
      await exit.finished.catch(() => {});
    }
    onRemoved(device.id);
    toast(t('settings.security.apps.removed'));
  };
  return (
    <Cell rowRef={row} label={device.name} sub={time}>
      <ConfirmButton onConfirm={remove} confirmLabel={t('settings.security.confirmRemove')} pendingLabel={t('settings.security.removing')}>
        {t('settings.security.remove')}
      </ConfirmButton>
    </Cell>
  );
}

export function MobileAppDevices({ apps, tz }: { apps: SyncTokensState; tz: string }) {
  const list = apps.devices?.tokens ?? [];
  return (
    <>
      <div className="cell app-devices">
        <CalendsAppIcon size={24} />
        <span className="app-device-info">
          <span>{t('settings.security.apps.title')}</span>
          {list.length > 0 && <span className="app-device-count">{t('settings.security.deviceCount', { count: list.length })}</span>}
        </span>
        <button type="button" className="btn plain app-token-link" onClick={() => apps.setSheet('token')}>
          {t('settings.security.apps.advanced')}
        </button>
        <ConnectDeviceButton apps={apps} />
      </div>
      {apps.failed && <LoadFailed onRetry={() => void apps.load()} />}
      {list.map((device) => (
        <DeviceRow key={device.id} device={device} tz={tz} onRemoved={apps.removed} />
      ))}
    </>
  );
}

/** 收起后保留一个入口，只在主动展开时展示操作。 */
export function MobileAppBottomSection({ apps, onPinToTop }: { apps: SyncTokensState; onPinToTop: () => void }) {
  const [open, setOpen] = useState(false);
  return (
    <Group>
      <button type="button" className="cell tap app-dock-toggle" aria-expanded={open} onClick={() => setOpen(!open)}>
        <CalendsAppIcon size={24} />
        <span className="grow">{t('settings.security.apps.entry')}</span>
        <span className="disclose">
          <Icon name="down" />
        </span>
      </button>
      {open && (
        <div className="cell app-docked">
          <div className="app-entry-actions">
            <AppsLink />
            <ConnectDeviceButton apps={apps} />
          </div>
          <div className="app-dock-tools">
            <button type="button" className="btn plain" onClick={() => apps.setSheet('token')}>
              <Icon name="key" size={15} />
              <span>{t('settings.security.apps.advanced')}</span>
            </button>
            <button type="button" className="btn plain" onClick={onPinToTop}>
              <Icon name="arrow-up" size={15} />
              <span>{t('settings.security.apps.pinToTop')}</span>
            </button>
          </div>
        </div>
      )}
    </Group>
  );
}

/** 扫码连接与手动生成令牌弹窗：供顶部卡片与底部折叠入口共用 */
export function MobileAppSheets({ apps }: { apps: SyncTokensState }) {
  return (
    <>
      {apps.sheet === 'pair' && (
        <PairSheet
          onAdvanced={() => apps.setSheet('token')}
          onClose={() => apps.setSheet(undefined)}
          onConnected={(device) => {
            void apps.load();
            apps.setSheet(undefined);
            toast(t('settings.security.apps.connected', { name: device.name }), 'success');
          }}
        />
      )}
      {apps.sheet === 'token' && <ConnectAppSheet onClose={() => apps.setSheet(undefined)} onCreated={() => void apps.load()} />}
    </>
  );
}

/** 本服务器给 App 用的地址：站点根加部署前缀，不带结尾斜杠 */
const serverUrl = () => `${location.origin}${base('/')}`.replace(/\/$/, '');
/** 与 App 的扫码地址判断一致。只按浏览器已规范化的主机名提示，不解析 DNS，也不改变配对权限。 */
function pairingHttpWarning({ protocol, hostname }: Pick<Location, 'protocol' | 'hostname'>) {
  if (protocol !== 'http:') return;
  const host = hostname.toLowerCase();
  if (host === 'localhost' || host.endsWith('.localhost') || host.endsWith('.local')) return 'local';
  if (host === '[::1]' || /^\[(?:f[cd][0-9a-f]{2}|fe[89ab][0-9a-f]):/.test(host)) return 'local';
  if (!/^\d+(?:\.\d+){3}$/.test(host)) return 'public';
  const [a, b] = host.split('.').map(Number);
  const local =
    a === 10 || a === 127 || (a === 192 && b === 168) || (a === 172 && b >= 16 && b <= 31) || (a === 169 && b === 254) || (a === 100 && b >= 64 && b <= 127);
  return local ? 'local' : 'public';
}

/** 本地生成的二维码（uqr，无网络请求）；始终白底黑块，深色模式下也能扫 */
function QrCode({ text, dim }: { text: string; dim?: boolean }) {
  const { size, path } = useMemo(() => {
    const qr = encode(text, { ecc: 'M', border: 4 });
    let d = '';
    qr.data.forEach((row, y) => row.forEach((on, x) => on && (d += `M${x} ${y}h1v1h-1z`)));
    return { size: qr.size, path: d };
  }, [text]);
  return (
    <svg
      className="pair-qr"
      viewBox={`0 0 ${size} ${size}`}
      shapeRendering="crispEdges"
      role="img"
      aria-label={t('settings.security.apps.scan')}
      style={{ opacity: dim ? 0.15 : 1 }}
    >
      <rect width={size} height={size} fill="#fff" />
      <path d={path} fill="#000" />
    </svg>
  );
}

type PairStatus = { status: 'pending' | 'expired' | 'invalid' } | { status: 'connected'; device: { id: string; name: string } };

/** 仅在手机 / iPad 等移动设备上主推一键唤起；桌面端保留扫码为主，避免未装桌面协议时点击报错。 */
export function isMobilePairingDevice(
  nav: Partial<Pick<Navigator, 'userAgent' | 'platform' | 'maxTouchPoints'>> = typeof navigator !== 'undefined' ? navigator : {},
): boolean {
  const ua = nav.userAgent ?? '';
  if (/iPhone|iPad|iPod|Android|HarmonyOS|OpenHarmony|Mobile/i.test(ua)) return true;
  return nav.platform === 'MacIntel' && (nav.maxTouchPoints ?? 0) > 1;
}

export function PairCopyRow({
  label,
  value,
  mono,
  link,
  dim,
  disabled,
  copied,
  onCopy,
}: {
  label: string;
  value: string;
  mono?: boolean;
  link?: boolean;
  dim?: boolean;
  disabled?: boolean;
  copied: boolean;
  onCopy: () => void;
}) {
  return (
    <button type="button" className="cell tap pair-copy-row" disabled={disabled || !value} onClick={onCopy}>
      <span className="pair-copy-meta">
        <span className="pair-copy-label">{label}</span>
        <span className={`pair-copy-val${mono ? ' mono' : ''}${link ? ' link' : ''}`} style={dim ? { opacity: 0.4 } : undefined}>
          {value || '\u00a0'}
        </span>
      </span>
      <span className={`pair-copy-tag${copied ? ' copied' : ''}`}>
        <Icon name={copied ? 'check' : 'copy'} size={14} />
        <span>{copied ? t('settings.security.apps.copied') : t('settings.security.apps.copy')}</span>
      </span>
    </button>
  );
}

/**
 * 扫码 / 一键唤起连接手机：生成一次性配对码（5 分钟、用一次），二维码与唤起链接均为 subpulse://connect?server=…&code=…。
 * 二维码始终置顶；移动端在下方增加「在 SubPulse 中打开」主按钮，桌面端不展示该按钮以免无协议时报错，
 * 手动模式提供服务器、配对码与配对链接一键复制。
 * 倒计时按服务器给的 ttlMs 与本地单调时钟，不受两端时钟偏差影响；码有效期间每 3 秒凭码查一次兑换结果，
 * 只有这个码换出的令牌才算连上（别的标签页手动签发不算），过期或被新码覆盖即停查。
 */
export function PairSheet({
  onClose,
  onConnected,
  onAdvanced,
  mobile,
}: {
  onClose: () => void;
  onConnected: (device: { id: string; name: string }) => void;
  onAdvanced: () => void;
  mobile?: boolean;
}) {
  const isMobile = useMemo(() => (mobile !== undefined ? mobile : isMobilePairingDevice()), [mobile]);
  const [pair, setPair] = useState<{ code: string; deadline: number; gone?: boolean }>();
  const [now, setNow] = useState(() => performance.now());
  const [manual, setManual] = useState(false);
  const [copied, setCopied] = useState<'server' | 'code' | 'link'>();
  const server = serverUrl();
  const warning = pairingHttpWarning(location);
  // 连点「重新生成」时只认最后一次请求的结果，先回来的旧响应丢弃
  const seq = useRef(0);
  const copyTimer = useRef<ReturnType<typeof setTimeout>>(undefined);
  useEffect(() => () => clearTimeout(copyTimer.current), []);
  const copy = (field: 'server' | 'code' | 'link', value: string) => {
    void copyText(value, t('settings.security.apps.copied')).then((ok) => {
      if (!ok) return;
      setCopied(field);
      clearTimeout(copyTimer.current);
      copyTimer.current = setTimeout(() => setCopied((cur) => (cur === field ? undefined : cur)), 1600);
    });
  };
  const generate = () => {
    const n = ++seq.current;
    clearTimeout(copyTimer.current);
    setCopied(undefined);
    setPair(undefined);
    return run(async () => {
      const r = await api<{ code: string; ttlMs: number }>('/api/sync/pair', { method: 'POST' });
      if (n === seq.current) {
        const at = performance.now();
        setNow(at);
        setPair({ code: r.code, deadline: at + r.ttlMs });
      }
    });
  };
  useEffect(() => void generate(), []);
  const left = pair && !pair.gone ? Math.max(0, pair.deadline - now) : 0;
  const expired = !!pair && left === 0;
  const live = !!pair && !expired;
  useEffect(() => {
    if (!live) return;
    const id = setInterval(() => setNow(performance.now()), 1000);
    return () => clearInterval(id);
  }, [live]);
  const connected = useEffectEvent(onConnected);
  const code = live ? pair.code : undefined;
  useEffect(() => {
    if (!code) return;
    let stop = false;
    const id = setInterval(() => {
      api<PairStatus>('/api/sync/pair/status', { method: 'POST', body: JSON.stringify({ code }) }).then(
        (v) => {
          if (stop) return;
          if (v.status === 'connected') {
            stop = true;
            connected(v.device);
          } else if (v.status !== 'pending') setPair((p) => (p?.code === code ? { ...p, gone: true } : p));
        },
        () => undefined,
      );
    }, 3000);
    return () => {
      stop = true;
      clearInterval(id);
    };
  }, [code]);
  const secs = Math.ceil(left / 1000);
  const clock = `${Math.floor(secs / 60)}:${String(secs % 60).padStart(2, '0')}`;
  const url = pair ? `subpulse://connect?server=${encodeURIComponent(server)}&code=${encodeURIComponent(pair.code)}` : '';
  return (
    <Sheet
      narrow
      title={t('settings.security.apps.pair')}
      onClose={onClose}
      foot={
        <>
          <button className="btn" onClick={generate}>
            {t('settings.security.apps.regenerate')}
          </button>
          <span className="grow" />
          <button className="btn primary" onClick={onClose}>
            {t('settings.security.apps.done')}
          </button>
        </>
      }
    >
      <div className="stack">
        {warning && (
          <p className="pair-warn" role="alert">
            {warning === 'local' ? t('settings.security.apps.localHttpWarn') : t('settings.security.apps.httpsWarn')}
          </p>
        )}
        <div className="pair-box">
          <div className="pair-hint-slot">
            <p className={`pair-hint${manual ? ' is-hidden' : ''}`} aria-hidden={manual || undefined}>
              {t('settings.security.apps.scan')}
            </p>
            <p className={`pair-hint${manual ? '' : ' is-hidden'}`} aria-hidden={!manual || undefined}>
              {t('settings.security.apps.manualHint')}
            </p>
          </div>
          <div className="pair-stage">
            {manual ? (
              <div className="pair-manual">
                <div className="group-body">
                  <PairCopyRow label={t('settings.security.apps.server')} value={server} copied={copied === 'server'} onCopy={() => copy('server', server)} />
                  <PairCopyRow
                    label={t('settings.security.apps.code')}
                    value={pair?.code ?? ''}
                    mono
                    dim={expired}
                    disabled={!pair || expired}
                    copied={copied === 'code'}
                    onCopy={() => pair && copy('code', pair.code)}
                  />
                  <PairCopyRow
                    label={t('settings.security.apps.link')}
                    value={url}
                    link
                    dim={expired}
                    disabled={!live}
                    copied={copied === 'link'}
                    onCopy={() => live && copy('link', url)}
                  />
                </div>
              </div>
            ) : pair ? (
              <QrCode text={url} dim={expired} />
            ) : (
              <div className="pair-qr" />
            )}
          </div>
          <p className="pair-hint" aria-live="polite" style={expired ? { color: 'var(--red)' } : undefined}>
            {!pair ? '\u00a0' : expired ? t('settings.security.apps.expired') : t('settings.security.apps.expiresIn', { time: clock })}
          </p>
          <div className="pair-actions">
            {isMobile && !manual && (
              <a
                className="btn primary pair-open-btn"
                href={live ? url : undefined}
                aria-disabled={!live || undefined}
                onClick={(e) => {
                  if (!live) e.preventDefault();
                }}
              >
                <span>{t('settings.security.apps.openInApp')}</span>
                <ArrowUpRight size={15} />
              </a>
            )}
            <button type="button" className="btn tinted pair-mode-btn" aria-pressed={manual} onClick={() => setManual((m) => !m)}>
              {manual ? t('settings.security.apps.backToQr') : t('settings.security.apps.manual')}
            </button>
          </div>
          <button type="button" className="as-link" onClick={onAdvanced}>
            {t('settings.security.apps.advanced')}
          </button>
        </div>
      </div>
    </Sheet>
  );
}

function ConnectAppSheet({ onClose, onCreated }: { onClose: () => void; onCreated: () => void }) {
  const [name, setName] = useState(deviceName());
  // 明文令牌只留在这个弹层里，关闭即丢弃
  const [token, setToken] = useState<string>();
  const server = serverUrl();
  const create = () =>
    run(async () => {
      const r = await api<{ token: string }>('/api/sync/tokens', { method: 'POST', body: JSON.stringify({ name: name.trim() }) });
      setToken(r.token);
      onCreated();
    });
  return (
    <Sheet
      narrow
      title={t('settings.security.apps.advanced')}
      onClose={onClose}
      foot={
        <>
          <span className="grow" />
          {token ? (
            <button className="btn primary" onClick={onClose}>
              {t('settings.security.apps.done')}
            </button>
          ) : (
            <>
              <button className="btn" onClick={onClose}>
                {t('settings.security.apps.cancel')}
              </button>
              <button className="btn primary" disabled={!name.trim()} onClick={create}>
                {t('settings.security.apps.generate')}
              </button>
            </>
          )}
        </>
      }
    >
      <div className="stack">
        {token ? (
          <Group foot={t('settings.security.apps.tokenOnce')}>
            <Cell label={t('settings.security.apps.server')} sub={server} onClick={() => copyText(server, t('settings.security.apps.copied'))} />
            <Cell label={t('settings.security.apps.token')} sub={token} onClick={() => copyText(token, t('settings.security.apps.copied'))} />
          </Group>
        ) : (
          <Group foot={t('settings.security.apps.foot')}>
            <Cell label={t('settings.security.apps.name')}>
              <input value={name} maxLength={60} onChange={(e) => setName((e.target as HTMLInputElement).value)} />
            </Cell>
          </Group>
        )}
      </div>
    </Sheet>
  );
}
