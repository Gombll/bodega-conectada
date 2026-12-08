const paths = {
  sell: 'M4 5h2l2.2 9.2a1 1 0 0 0 1 .8h8.3a1 1 0 0 0 1-.8L20 8H7M10 19.5a1 1 0 1 0 0-.01M17 19.5a1 1 0 1 0 0-.01',
  boxes: 'M4 8l8-4 8 4-8 4-8-4zm0 0v8l8 4m-8-12l8 4m0 8l8-4V8m-8 12v-8',
  sync: 'M4 12a8 8 0 0 1 13.7-5.6L20 8.7M20 4v4.7h-4.7M20 12a8 8 0 0 1-13.7 5.6L4 15.3M4 20v-4.7h4.7',
  receipt: 'M5 8h14l-1.2 11.1a1 1 0 0 1-1 .9H7.2a1 1 0 0 1-1-.9L5 8zm4 2V7a3 3 0 0 1 6 0v3',
  chart: 'M5 19V11M12 19V5M19 19v-6M3 19h18',
  log: 'M7 4h10a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1zm2 4h6m-6 4h6m-6 4h4',
  people: 'M9 11a3.5 3.5 0 1 0 0-7 3.5 3.5 0 0 0 0 7zm-6 9a6 6 0 0 1 12 0m1.5-9a3 3 0 1 0 0-6m2.5 15a5 5 0 0 0-3-4.6',
  out: 'M15 4h3a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2h-3M10 16l-4-4 4-4M6 12h10',
} as const

export type IconName = keyof typeof paths

export function Icon({ name, className = 'nav-icon' }: { name: IconName; className?: string }) {
  return (
    <svg className={className} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
      strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d={paths[name]} />
    </svg>
  )
}
