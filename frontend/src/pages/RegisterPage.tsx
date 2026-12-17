import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { api, ApiError, type Gender } from '../api';
import { todayIso } from '../dates';
import { Card, Field, FormError, MessageCard, SubmitButton } from '../components/ui';
import { validateConfirm, validateDob, validateEmail, validateFullName, validatePassword } from '../validation';

export default function RegisterPage() {
  const [fullName, setFullName] = useState('');
  const [dob, setDob] = useState('');
  const [gender, setGender] = useState<Gender | ''>('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [errors, setErrors] = useState<Record<string, string | undefined>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [done, setDone] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string | undefined> = {
      fullName: validateFullName(fullName),
      dateOfBirth: validateDob(dob, todayIso()),
      gender: gender ? undefined : 'Please choose Male or Female',
      email: validateEmail(email),
      password: validatePassword(password),
      confirm: validateConfirm(password, confirm),
    };
    setErrors(found);
    setFormError(null);
    if (Object.values(found).some(Boolean) || !gender) return;

    setBusy(true);
    try {
      await api.register({
        email: email.trim(),
        password,
        fullName: fullName.trim(),
        dateOfBirth: dob,
        gender,
        timeZone: Intl.DateTimeFormat().resolvedOptions().timeZone,
      });
      setDone(true);
    } catch (err) {
      if (err instanceof ApiError) {
        setErrors(err.fieldErrors);
        setFormError(Object.keys(err.fieldErrors).length ? null : err.message);
      } else {
        setFormError('Something went wrong. Please try again.');
      }
    } finally {
      setBusy(false);
    }
  }

  if (done) {
    return (
      <MessageCard
        title="Check your email"
        text="If that address can be registered, we've sent a verification link to it. Open the link to activate your account."
      />
    );
  }

  return (
    <Card title="Register" subtitle="Your user name is your email address. We'll send a verification link to it.">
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
        <Field label="User name (email address)" id="email" type="email" autoComplete="email"
               value={email} onChange={setEmail} error={errors.email} />
        <Field label="Password" id="password" type="password" autoComplete="new-password"
               value={password} onChange={setPassword} error={errors.password} />
        <Field label="Confirm password" id="confirm" type="password" autoComplete="new-password"
               value={confirm} onChange={setConfirm} error={errors.confirm} />
        <FormError message={formError} />
        <SubmitButton busy={busy}>Register</SubmitButton>
      </form>
      <div className="links"><Link to="/login">Back to log in</Link></div>
    </Card>
  );
}
