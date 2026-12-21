import type { ButtonHTMLAttributes, ReactNode } from 'react';
import { Spinner } from '@/shared/ui/Spinner';
import { cn } from '@/shared/lib/cn';

/**
 * 管理端通用按钮，统一颜色、尺寸、加载态和图标入口。
 */
type ButtonVariant = 'primary' | 'secondary' | 'ghost' | 'danger' | 'soft';
type ButtonSize = 'sm' | 'md';

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant;
  size?: ButtonSize;
  icon?: ReactNode;
  loading?: boolean;
}

const variantClasses: Record<ButtonVariant, string> = {
  primary:
    'border-salon-accent bg-salon-accent text-white shadow-sm shadow-salon-accent/15 hover:border-[#66508f] hover:bg-[#66508f] active:translate-y-px dark:border-violet-400 dark:bg-violet-400 dark:text-violet-950 dark:hover:bg-violet-300',
  secondary:
    'border-zinc-300 bg-white text-salon-ink hover:border-zinc-400 hover:bg-stone-50 dark:border-zinc-600 dark:bg-zinc-900 dark:text-zinc-100 dark:hover:bg-zinc-800',
  ghost:
    'border-zinc-300 bg-transparent text-zinc-700 hover:border-zinc-400 hover:bg-zinc-100 hover:text-zinc-950 dark:border-zinc-600 dark:text-zinc-200 dark:hover:border-zinc-500 dark:hover:bg-zinc-800 dark:hover:text-white',
  danger:
    'border-rose-300 bg-rose-50 text-rose-700 hover:border-rose-400 hover:bg-rose-100 dark:border-rose-700 dark:bg-rose-950/40 dark:text-rose-300 dark:hover:bg-rose-950',
  soft: 'border-violet-300 bg-violet-50 text-violet-800 hover:border-violet-400 hover:bg-violet-100 dark:border-violet-700 dark:bg-violet-950/40 dark:text-violet-200 dark:hover:bg-violet-900/50',
};

const sizeClasses: Record<ButtonSize, string> = {
  sm: 'h-8 gap-1.5 px-2.5 text-xs',
  md: 'h-10 gap-2 px-4 text-sm',
};

export function Button({
  className,
  children,
  disabled,
  icon,
  loading,
  size = 'md',
  type = 'button',
  variant = 'primary',
  ...props
}: ButtonProps) {
  return (
    <button
      className={cn(
        'inline-flex shrink-0 items-center justify-center whitespace-nowrap rounded-lg border font-medium transition duration-200 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-salon-accent/50 focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-45 dark:focus-visible:ring-offset-zinc-950 motion-reduce:transition-none',
        variantClasses[variant],
        sizeClasses[size],
        className,
      )}
      disabled={disabled || loading}
      type={type}
      {...props}
    >
      {loading ? <Spinner className="size-4" /> : icon}
      {children}
    </button>
  );
}
