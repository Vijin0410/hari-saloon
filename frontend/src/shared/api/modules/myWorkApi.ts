import { get } from '@/shared/api/client';
import type { WorkRange } from '@/features/myWork/model/myWorkSchemas';
import type { WorkReport, Source } from '@/features/myWork/model/myWorkTypes';

export function getMyWork(
  params: WorkRange & { sourceType?: Source; pageNum: number; pageSize: number },
) {
  return get<WorkReport>('/v1/my-work/report', { params });
}
