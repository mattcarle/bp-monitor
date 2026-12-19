import { useState, type FormEvent } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { api, ApiError, type Gender } from '../api';
import { useAuth } from '../auth/AuthContext';
import { todayIso } from '../dates';
import { Card, Field, FormError, SubmitButton } from '../components/ui';
import { validateDob, validateFullName } from '../validation';

/** First visit: the account exists at the identity provider; BP Monitor just needs a few details of its own. */
export default function WelcomePage() {
  const { pendingProfile, refresh, logout } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const from = (location.state as { from?: { pathname: string; search: string } } | null)?.from;

  const [fullName, setFullName] = useState(pendingProfile?.fullName ?? '');
  const [dob, setDob] = useState('');
  const [gender, setGender] = useState<Gender | ''>('');
  const [errors, setErrors] = useState<Record<string, string | undefined>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string | undefined> = {
      fullName: validateFullName(fullName),
      dateOfBirth: validateDob(dob, todayIso()),
      gender: gender ? undefined : 'Please choose Male or Female',
    };
    setErrors(found);
    setFormError(null);
    if (Object.values(found).some(Boolean) || !gender) return;

    setBusy(true);
    try {
      await api.createProfile({
        fullName: fullName.trim(),
        dateOfBirth: dob,
        gender,
        timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      });
      await refresh(); // now has a profile, so the routes let them in
      navigate(from ? from.pathname + from.search : '/', { replace: true });
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors);
        setFormError(Object.keys(err.fieldErrors).length ? null : err.message);
      } else {
        setFormError('Something went wrong. Please try again.');
      }
      setBusy(false);
    }
  }

  return (
    <Card title="Welcome to BP Monitor" subtitle={`You're signed in as ${pendingProfile?.email}. Tell us a little about you to get started.`}>
      <form onSubmit={onSubmit} noValidate>
        <Field label="Full name" id="fullName" type="text" autoComplete="name" autoFocus
               value={fullName} onChange={setFullName} error={errors.fullName} />
        <Field label="Date of birth" id="dob" type="date" autoComplete="bday" max={todayIso()}
               value={dob} onChange={setDob} error={errors.dateOfBirth} />
        <fieldset className="choice" aria-describedby={errors.gender ? 'gender-error' : undefined}>
          <legend>Gender</legend>
          {(['MALE', 'FEMALE'] as const).map((g) => (
            <label key={g} className={gender === g ? 'chip selected' : 'chip'}>
              <input type="radio" name="gender" value={g} checked={gender === g} onChange={() => setGender(g)} />
              {g === 'MALE' ? 'Male' : 'Female'}
            </label>
          ))}
        </fieldset>
        {errors.gender && <p className="error" id="gender-error">{errors.gender}</p>}
        <FormError message={formError} />
        <SubmitButton busy={busy}>Continue</SubmitButton>
      </form>
      <div className="links">
        <button type="button" className="link-btn" onClick={() => void logout()}>Not you? Log out</button>
      </div>
    </Card>
  );
}
