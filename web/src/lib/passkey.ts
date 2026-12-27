import { api, ApiError, passkeyApi } from './api';

/** Face ID, Touch ID or a security key. The server never sees a face, only a signature. */
export const canUsePasskey = () => 'PublicKeyCredential' in window;

const toBytes = (s: string) => Uint8Array.from(atob(s.replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
const toText = (b: ArrayBuffer) => btoa(String.fromCharCode(...new Uint8Array(b))).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');

type Id = { type: 'public-key'; id: string; transports?: AuthenticatorTransport[] };
type Create = Omit<PublicKeyCredentialCreationOptions, 'challenge' | 'user' | 'excludeCredentials'> & { challenge: string; user: { id: string; name: string; displayName: string }; excludeCredentials?: Id[] };
type Get = Omit<PublicKeyCredentialRequestOptions, 'challenge' | 'allowCredentials'> & { challenge: string; allowCredentials?: Id[] };
const ids = (list?: Id[]) => list?.map((c) => ({ ...c, id: toBytes(c.id) }));

/** Runs the phone's own dialog. Closing it is not an error worth a scary message. */
async function ask(dialog: () => Promise<Credential | null>) {
  try {
    const c = await dialog();
    if (c) return c as PublicKeyCredential;
  } catch (e) {
    if (e instanceof DOMException && e.name === 'InvalidStateError') throw new ApiError(400, 'PASSKEY', 'This device already has a passkey for this app.');
  }
  throw new ApiError(400, 'PASSKEY', 'The passkey was not used. Try again, or use your password.');
}

export async function addPasskey(label: string) {
  const o = await passkeyApi<Create>('/webauthn/register/options');
  const c = await ask(() => navigator.credentials.create({ publicKey: { ...o, challenge: toBytes(o.challenge), user: { ...o.user, id: toBytes(o.user.id) }, excludeCredentials: ids(o.excludeCredentials) } }));
  const r = c.response as AuthenticatorAttestationResponse;
  await passkeyApi('/webauthn/register', { publicKey: { label, credential: {
    id: c.id, rawId: toText(c.rawId), type: c.type, authenticatorAttachment: c.authenticatorAttachment, clientExtensionResults: {},
    response: { attestationObject: toText(r.attestationObject), clientDataJSON: toText(r.clientDataJSON), transports: r.getTransports?.() ?? [] },
  } } });
}

export async function passkeyLogin() {
  const o = await passkeyApi<Get>('/webauthn/authenticate/options');
  const c = await ask(() => navigator.credentials.get({ publicKey: { ...o, challenge: toBytes(o.challenge), allowCredentials: ids(o.allowCredentials) } }));
  const r = c.response as AuthenticatorAssertionResponse;
  try {
    await passkeyApi('/login/webauthn', {
      id: c.id, rawId: toText(c.rawId), credType: c.type, authenticatorAttachment: c.authenticatorAttachment, clientExtensionResults: {},
      response: { authenticatorData: toText(r.authenticatorData), clientDataJSON: toText(r.clientDataJSON), signature: toText(r.signature), userHandle: r.userHandle ? toText(r.userHandle) : undefined },
    });
  } catch (e) {
    if (e instanceof ApiError && e.status === 401) throw new ApiError(401, 'PASSKEY', 'This passkey is not known here. Use your password.');
    throw e;
  }
  return api<{ name: string }>('/auth/me');
}
