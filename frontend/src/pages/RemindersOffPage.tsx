import { useEffect, useRef, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { api } from '../api';
import { Card, MessageCard } from '../components/ui';

/** The "turn off reminders" link of a reminder email: works whether or not the user is logged in. */
export default function RemindersOffPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [result, setResult] = useState<{ ok: boolean; text: string } | null>(null);
  const started = useRef(false);

  useEffect(() => {
    if (started.current) return; // StrictMode runs effects twice in dev
    started.current = true;
    if (!token) {
      setResult({ ok: false, text: 'This link is not valid.' });
      return;
    }
    api.remindersOff(token)
      .then((r) => setResult({ ok: true, text: `Reminders are now off for the schedule ${r.scheduleName}. You can turn them back on by editing the schedule.` }))
      .catch(() => setResult({ ok: false, text: 'This link is not valid, or the schedule has been deleted.' }));
  }, [token]);

  if (!result) return <Card title="Turning off reminders"><p>One moment…</p></Card>;
  return <MessageCard title={result.ok ? 'Reminders turned off' : 'Link not valid'} text={result.text}
                      link={{ to: '/', label: 'Open BP Monitor' }} />;
}
