import { useEffect, useRef, type ReactNode } from 'react'

/** Modal sobre <dialog> nativo: foco atrapado, Esc para cerrar y fondo inerte sin código extra. */
export function Modal({ open, title, onClose, children }: { open: boolean; title: string; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  useEffect(() => {
    const d = ref.current
    if (!d) return
    if (open && !d.open) d.showModal()
    if (!open && d.open) d.close()
  }, [open])
  return (
    <dialog ref={ref} className="dialog" onClose={onClose} aria-labelledby="dialog-title">
      <h2 id="dialog-title" className="dialog-title">{title}</h2>
      {open && children}
    </dialog>
  )
}
