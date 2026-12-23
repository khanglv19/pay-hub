import type { ComponentProps } from "react";

export const buttonStyle =
  "flex min-h-12 w-full items-center justify-center gap-2 rounded-xl bg-note px-5 font-semibold text-white transition-colors hover:bg-note-deep disabled:opacity-55";

export function Button({ className = "", ...props }: ComponentProps<"button">) {
  return <button className={`${buttonStyle} ${className}`} {...props} />;
}

export function TextButton({ className = "", ...props }: ComponentProps<"button">) {
  return (
    <button
      type="button"
      className={`min-h-11 font-medium text-note underline underline-offset-4 disabled:opacity-55 ${className}`}
      {...props}
    />
  );
}

export function Field({ label, hint, ...props }: ComponentProps<"input"> & { label: string; hint?: string }) {
  const hintId = hint ? `${props.name}-hint` : undefined;
  return (
    <div>
      <label className="block">
        <span className="mb-1.5 block text-sm font-medium">{label}</span>
        <input
          aria-describedby={hintId}
          className="h-12 w-full rounded-xl border border-line bg-white px-4 text-base outline-offset-0 placeholder:text-muted/60"
          {...props}
        />
      </label>
      {hint && (
        <p id={hintId} className="mt-1.5 text-sm text-muted">
          {hint}
        </p>
      )}
    </div>
  );
}

export function Select({ label, children, ...props }: ComponentProps<"select"> & { label: string }) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-sm font-medium">{label}</span>
      <select className="h-12 w-full rounded-xl border border-line bg-white px-3 text-base" {...props}>
        {children}
      </select>
    </label>
  );
}

export function ErrorText({ children }: { children?: string }) {
  return (
    <p role="alert" className="font-medium text-danger empty:hidden">
      {children}
    </p>
  );
}
