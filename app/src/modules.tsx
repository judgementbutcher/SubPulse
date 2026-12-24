// 登记表：核心模块的导航项与路由。顺序即默认的侧栏顺序。
// eager 页面静态导入、随首屏打包；其余用 lazy()，用到才下载。
import { lazy } from 'react';
import { Carpool } from './views/Carpool.tsx';
import { PeopleView } from './views/People.tsx';
// 订阅详情与编辑页是 App 级弹窗，不在这里用；占住原来的导入位置，打包后的样式顺序才不变
import './views/Detail.tsx';
import './views/Editor.tsx';
import { List } from './views/List.tsx';
import { Overview, OVERVIEW_SECTIONS } from './views/Overview.tsx';
import { Report } from './views/Report.tsx';
import { Settings } from './views/Settings.tsx';
import { sectionsFor, type ModuleDef, type RouteDef } from './registry.ts';

// AI 助手页带着 Markdown 渲染器（Streamdown），按需加载，不拖慢其他页面的首屏
export const loadAssistant = () => import('./views/Assistant.tsx');
const Assistant = lazy(() => loadAssistant().then((m) => ({ default: m.Assistant })));
// 日历与钱包不在首屏：按需加载，首屏渲染后空闲时预取，切过去不用等
export const loadCalendar = () => import('./views/Calendar.tsx');
export const loadWallet = () => import('./views/Wallet.tsx');
const Calendar = lazy(() => loadCalendar().then((m) => ({ default: m.Calendar })));
const Wallet = lazy(() => loadWallet().then((m) => ({ default: m.Wallet })));

export const MODULES: ModuleDef[] = [
  {
    id: 'overview',
    nav: { icon: 'home', label: 'overview', hideable: false },
    sections: OVERVIEW_SECTIONS,
    routes: [
      {
        match: 'overview',
        eager: true,
        render: (app) => (
          <Overview state={app.state} today={app.today} onOpen={app.onOpen} onAdd={app.onAdd} sections={sectionsFor(MODULES, 'overview.section')} />
        ),
      },
    ],
  },
  {
    id: 'list',
    nav: { icon: 'list', label: 'list', hideable: false, startOption: true },
    routes: [
      { match: 'list', eager: true, render: (app) => <List key="all" state={app.state} today={app.today} onOpen={app.onOpen} onAdd={app.onAdd} /> },
      {
        match: 'cat/*',
        eager: true,
        render: (app) => <List key={app.route} state={app.state} today={app.today} onOpen={app.onOpen} onAdd={app.onAdd} category={app.route.slice(4)} />,
      },
    ],
  },
  {
    id: 'calendar',
    nav: { icon: 'cal', label: 'calendar', hideable: true, startOption: true },
    routes: [{ match: 'calendar', eager: false, render: (app) => <Calendar state={app.state} today={app.today} onOpen={app.onOpen} onIcs={app.onIcs} /> }],
  },
  {
    id: 'report',
    nav: { icon: 'chart', label: 'report', hideable: true, startOption: true },
    routes: [{ match: 'report', eager: true, render: (app) => <Report state={app.state} today={app.today} onOpen={app.onOpen} onReview={app.onReview} /> }],
  },
  {
    id: 'wallet',
    nav: { icon: 'wallet', label: 'wallet', hideable: true, startOption: true },
    routes: [{ match: 'wallet', eager: false, render: (app) => <Wallet state={app.state} today={app.today} onOpen={app.onOpen} /> }],
  },
  {
    id: 'family',
    nav: { icon: 'users', label: 'family', hideable: true },
    routes: [
      { match: 'family', eager: true, render: (app) => <Carpool state={app.state} today={app.today} onOpen={app.onOpen} /> },
      {
        match: 'family/people',
        eager: true,
        render: (app) =>
          app.readonly ? (
            <Carpool state={app.state} today={app.today} onOpen={app.onOpen} />
          ) : (
            <PeopleView state={app.state} today={app.today} onOpen={app.onOpen} />
          ),
      },
    ],
  },
  {
    id: 'assistant',
    nav: { icon: 'chat', label: 'assistant', hideable: true, phoneNeedsWrite: true },
    routes: [
      {
        match: 'assistant',
        eager: false,
        render: (app) => (app.readonly ? null : <Assistant state={app.state} today={app.today} onOpen={app.onOpen} switcher={app.switcher} />),
      },
    ],
  },
];

/** 设置不在可排序的模块里：固定在侧栏底部、手机「更多」内圈和命令面板末尾 */
export const SETTINGS: Pick<ModuleDef, 'id' | 'routes'> = {
  id: 'settings',
  routes: [
    { match: 'settings', eager: true, render: (app) => (app.readonly ? null : <Settings state={app.state} today={app.today} modules={MODULES} />) },
  ],
};

export const ROUTES: RouteDef[] = [...MODULES.flatMap((m) => m.routes), ...SETTINGS.routes];
