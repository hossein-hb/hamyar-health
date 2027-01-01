/** Text helpers shared by the saved-address dialog and the slot address selector. */

export interface AddressTextParts {
  label?: string | null;
  province?: string | null;
  city?: string | null;
  district?: string | null;
  addressLine?: string | null;
}

export function formatAddressText(address: AddressTextParts): string {
  return [address.province, address.city, address.district, address.addressLine]
    .filter((part): part is string => Boolean(part && part.trim()))
    .map((part) => part.trim())
    .join('، ');
}

export function formatAddressOption(address: AddressTextParts): string {
  const text = formatAddressText(address);
  const label = address.label?.trim();
  if (label && text) return `${label} — ${text}`;
  return label || text || 'آدرس بدون عنوان';
}
