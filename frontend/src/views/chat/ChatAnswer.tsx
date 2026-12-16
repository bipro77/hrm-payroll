import { Link } from "react-router-dom";

export interface Answer {
  answer: string;
  items: string[];
  link: string | null;
}

/** One reply of the chat search, the same wherever it was asked. */
export default function ChatAnswer({ reply, onOpen }: { reply: Answer; onOpen?: () => void }) {
  return (
    <>
      <div>{reply.answer}</div>
      {reply.items.length > 0 && (
        <ul className="mb-1 mt-1">
          {reply.items.map((item, i) => <li key={i}>{item}</li>)}
        </ul>
      )}
      {reply.link && <Link to={reply.link} onClick={onOpen}>Open page</Link>}
    </>
  );
}
