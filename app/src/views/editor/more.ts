import type { Subscription } from '../../../../shared/types.ts';
import { isManual } from '../../../../shared/billing.ts';
import { hasAnyBundleLink } from '../../../../shared/bundle.ts';
import { isAssetLikeSub } from '../../../../shared/templates.ts';

/** Only fields rendered inside MoreFields affect its summary and initial disclosure. */
export function editorMoreKeys(f: Subscription, _domainCategory = false, hasChildren = false): string[] {
  const recurring = f.cycle.unit !== 'lifetime';
  return [
    !f.proxy && !hasAnyBundleLink(f) && hasChildren && 'editor.more.bundle',
    !f.proxy && !!f.perks?.length && 'detail.perk.titleShort',
    recurring && f.bonus && 'editor.more.bonus',
    recurring && (f.remindDays != null || f.remindSchedule != null) && 'editor.more.remind',
    recurring && ((!isManual(f) && (f.chargeLeadDays || f.cancelLeadDays)) || f.settlement === 'separate') && 'core.renewal.title',
    recurring && f.contract && 'core.contract.title',
    (f.url?.trim() || (!isAssetLikeSub(f) && f.manageUrl?.trim()) || f.icon?.trim()) && 'editor.more.links',
    !!f.tags?.length && 'editor.more.tags',
    f.notes?.trim() && 'editor.more.notes',
    !f.proxy && !!f.transfers?.length && 'detail.transfer.title',
  ].filter(Boolean) as string[];
}

export function editorMoreOpen(f: Subscription, isNew: boolean, domainCategory = false, hasChildren = false): boolean {
  return !isNew && editorMoreKeys(f, domainCategory, hasChildren).length > 0;
}
