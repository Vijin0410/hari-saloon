// 与后端生成的渠道单号约定一致。退款、充值与消费共享展示，不用于鉴权或记账。
export function tradeSource(no?: string | null) {
  if (!no) return null;
  if (/^(DY|DR|DYC)\d+$/.test(no)) return '抖音';
  if (/^(MT|MR|MTC)\d+$/.test(no)) return '美团';
  return null;
}
