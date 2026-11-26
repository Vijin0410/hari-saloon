import { get, post } from '@/shared/api/client';
import type { FinanceQuery } from '@/features/finance/model/financeTypes';
import type { ReconStatement, ReconcilePaymentPayload } from '@/features/finance/model/reconciliationTypes';
import type { StatementPayload } from '@/features/finance/model/reconciliationSchemas';
import type { PageData } from '@/types';
const base = '/v1/pay/reconciliation';
export const reconciliationApi = {
  statements: (query: FinanceQuery) => get<PageData<ReconStatement>>(base + '/statements/page', { params: query }),
  detail: (id: string) => get<ReconStatement>(base + '/statements/' + id + '/detail'),
  importStatement: (data: StatementPayload) => post<ReconStatement>(base + '/statements/import', data),
  confirm: (id: string, data: ReconcilePaymentPayload) => post<void>(base + '/' + id + '/confirm', data),
};
