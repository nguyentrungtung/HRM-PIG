import dayjs, { type Dayjs } from 'dayjs';
import type { CustomField } from '../api/useCustomFields';
import type { Employee, EmployeeRequest, Gender } from '../api/useEmployees';

const DATE = 'YYYY-MM-DD';

type Contact = { name?: string; relation?: string; phone?: string } | undefined;

/** Values of the employee form; dates as dayjs for the date pickers. */
export interface EmployeeFormValues {
  companyId?: string;
  unitId?: string;
  fullName?: string;
  attendanceCode?: string;
  dateOfBirth?: Dayjs;
  gender?: Gender;
  nationalId?: string;
  phone?: string;
  email?: string;
  hireDate?: Dayjs;
  jobTitle?: string;
  managerId?: string | null;
  address?: string;
  taxCode?: string;
  socialInsuranceNo?: string;
  bankAccount?: string;
  bankName?: string;
  emergencyContact?: Contact;
  dependents?: { fullName?: string; relation?: string; dateOfBirth?: Dayjs; taxCode?: string }[];
  education?: { level?: string; school?: string; major?: string; graduationYear?: number }[];
  /** Custom field values by field id: text, or dayjs for DATE fields (US-03). */
  customValues?: Record<string, CustomInput>;
}

/** One custom field input: text, a number or a picked day. */
export type CustomInput = string | number | Dayjs | null | undefined;

/** Required text: trimmed, '' when missing. */
function str(value: string | undefined): string {
  return value?.trim() ?? '';
}

/** Optional text: trimmed, null when empty. */
function text(value: string | undefined): string | null {
  const trimmed = str(value);
  return trimmed === '' ? null : trimmed;
}

function day(value: Dayjs | undefined): string {
  return value ? value.format(DATE) : '';
}

/** null → undefined, for form fields. */
function field<T>(value: T | null | undefined): T | undefined {
  return value ?? undefined;
}

function contactRequest(contact: Contact): EmployeeRequest['emergencyContact'] {
  return {
    name: text(contact?.name),
    relation: text(contact?.relation),
    phone: text(contact?.phone),
  };
}

function lists(values: EmployeeFormValues): Pick<EmployeeRequest, 'dependents' | 'education'> {
  return {
    dependents: (values.dependents ?? []).map((d) => ({
      fullName: str(d.fullName),
      relation: str(d.relation),
      dateOfBirth: d.dateOfBirth ? day(d.dateOfBirth) : null,
      taxCode: text(d.taxCode),
    })),
    education: (values.education ?? []).map((e) => ({
      level: str(e.level),
      school: str(e.school),
      major: text(e.major),
      graduationYear: e.graduationYear ?? null,
    })),
  };
}

/** One custom input → its stored text, or null when empty. */
function customText(value: CustomInput): string | null {
  if (value === null || value === undefined) {
    return null;
  }
  if (dayjs.isDayjs(value)) {
    return value.format(DATE);
  }
  return text(String(value));
}

/**
 * Custom values of the company's active fields; empty ones are left out (cleared). Without the field list nothing is
 * sent, so the stored values stay as they are.
 */
function customRequest(
  values: EmployeeFormValues,
  fields: readonly CustomField[] | undefined,
): Record<string, string> | null {
  if (!fields) {
    return null;
  }
  const result: Record<string, string> = {};
  for (const f of fields) {
    const value = customText(values.customValues?.[f.id]);
    if (value !== null) {
      result[f.id] = value;
    }
  }
  return result;
}

/** Form values → request body; empty optional fields are sent as null. */
export function toRequest(
  values: EmployeeFormValues,
  version?: number,
  fields?: readonly CustomField[],
): EmployeeRequest {
  return {
    companyId: str(values.companyId),
    unitId: str(values.unitId),
    fullName: str(values.fullName),
    attendanceCode: text(values.attendanceCode),
    dateOfBirth: day(values.dateOfBirth),
    gender: values.gender ?? 'OTHER',
    nationalId: str(values.nationalId),
    phone: str(values.phone),
    email: str(values.email),
    hireDate: day(values.hireDate),
    jobTitle: str(values.jobTitle),
    managerId: values.managerId ?? null,
    address: text(values.address),
    taxCode: text(values.taxCode),
    socialInsuranceNo: text(values.socialInsuranceNo),
    bankAccount: text(values.bankAccount),
    bankName: text(values.bankName),
    emergencyContact: contactRequest(values.emergencyContact),
    ...lists(values),
    version: version ?? null,
    customValues: customRequest(values, fields),
  };
}

function contactValues(e: Employee): Contact {
  const contact = e.emergencyContact;
  return {
    name: field(contact?.name),
    relation: field(contact?.relation),
    phone: field(contact?.phone),
  };
}

/** Stored custom values → inputs (DATE fields as dayjs). */
function customInputs(
  e: Employee,
  fields: readonly CustomField[] | undefined,
): Record<string, CustomInput> {
  const result: Record<string, CustomInput> = { ...e.customValues };
  for (const f of fields ?? []) {
    const value = e.customValues[f.id];
    if (f.type === 'DATE' && value) {
      result[f.id] = dayjs(value);
    }
  }
  return result;
}

/** A record → form values (only for records shown unmasked). */
export function fromEmployee(e: Employee, fields?: readonly CustomField[]): EmployeeFormValues {
  return {
    companyId: e.companyId,
    unitId: e.unitId,
    fullName: e.fullName,
    attendanceCode: field(e.attendanceCode),
    dateOfBirth: dayjs(e.dateOfBirth),
    gender: e.gender,
    nationalId: e.nationalId,
    phone: e.phone,
    email: e.email,
    hireDate: dayjs(e.hireDate),
    jobTitle: e.jobTitle,
    managerId: field(e.managerId),
    address: field(e.address),
    taxCode: field(e.taxCode),
    socialInsuranceNo: field(e.socialInsuranceNo),
    bankAccount: field(e.bankAccount),
    bankName: field(e.bankName),
    emergencyContact: contactValues(e),
    dependents: e.dependents.map((d) => ({
      fullName: d.fullName,
      relation: d.relation,
      dateOfBirth: d.dateOfBirth ? dayjs(d.dateOfBirth) : undefined,
      taxCode: field(d.taxCode),
    })),
    education: e.education.map((c) => ({
      level: c.level,
      school: c.school,
      major: field(c.major),
      graduationYear: field(c.graduationYear),
    })),
    customValues: customInputs(e, fields),
  };
}
