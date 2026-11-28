import Markdown from 'react-markdown'
import remarkGfm from 'remark-gfm'

/** Renders a passage stored as Markdown. Part 6 blanks are stored as [[131]]. */
export default function Passage({ text }: { text: string }) {
  const withBlanks = text.replace(/\[\[(\d+)\]\]/g, '**($1)** \\_\\_\\_\\_\\_\\_\\_')
  return (
    <div className="passage">
      <Markdown remarkPlugins={[remarkGfm]}>{withBlanks}</Markdown>
    </div>
  )
}

export function MarkdownText({ text }: { text: string }) {
  return (
    <div className="prose-lite text-sm leading-relaxed">
      <Markdown remarkPlugins={[remarkGfm]}>{text}</Markdown>
    </div>
  )
}
