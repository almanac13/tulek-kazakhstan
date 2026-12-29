export function Empty({ heading, children }: { heading: string; children?: string }) {
  return (
    <div>
      <p className="text-xl font-bold">{heading}</p>
      {children && <p className="mt-1 max-w-prose text-slate-700">{children}</p>}
    </div>
  );
}
