from datetime import date, datetime
from decimal import Decimal, InvalidOperation
from typing import Annotated, Literal
from uuid import UUID
from pydantic import BaseModel, ConfigDict, Field, StringConstraints, field_validator, model_validator
from .password_policy import MIN_PASSWORD_LENGTH, MAX_PASSWORD_LENGTH


class Strict(BaseModel):
    model_config = ConfigDict(extra='forbid', str_strip_whitespace=True)


Money = Annotated[str, Field(pattern=r'^\d{1,9}(\.\d{1,2})?$', max_length=12)]
PositiveInt = Annotated[int, Field(strict=True, gt=0, le=100000000)]
Bps = Annotated[int, Field(strict=True, ge=0, le=10000)]
Reference = Annotated[str, Field(min_length=3, max_length=100)]
Password = Annotated[str, StringConstraints(strip_whitespace=False)]


class Login(Strict):
    email: str = Field(min_length=3, max_length=254)
    password: Password = Field(min_length=1, max_length=200)
    mobile: bool = False


class PersonInput(Strict):
    name: str = Field(min_length=2, max_length=100)
    phone: str = Field(default='', max_length=30)
    notes: str = Field(default='', max_length=5000)
    status: Literal['Active', 'Inactive'] = 'Active'


class IPOImportInput(Strict):
    url: str = Field(min_length=1, max_length=2048)


class IPOInput(Strict):
    company: str = Field(min_length=2, max_length=150)
    symbol: str = Field(default='', max_length=12)
    category: Literal['Mainboard', 'SME'] = 'Mainboard'
    open_date: date
    close_date: date
    allotment_date: date
    listing_date: date
    price: Money
    price_low: Money
    lot_size: PositiveInt
    status: Literal['Upcoming', 'Open', 'Closed', 'Allotment Pending', 'Allotted', 'Listed', 'Completed']
    registrar: str = Field(default='', max_length=150)
    official_url: str = Field(default='', max_length=2048)
    notes: str = Field(default='', max_length=5000)

    @model_validator(mode='after')
    def validate_dates(self):
        if not self.symbol:
            self.symbol = self.company.split()[0].upper()[:12]
        if not self.open_date <= self.close_date <= self.allotment_date <= self.listing_date:
            raise ValueError('Opening, closing, allotment and listing dates must be chronological')
        if not Decimal(0) < Decimal(self.price_low) <= Decimal(self.price):
            raise ValueError('Price band must be positive and ordered')
        if self.official_url and not self.official_url.startswith('https://'):
            raise ValueError('Official URL must use HTTPS')
        return self


class ApplicationInput(Strict):
    ipo_id: str
    participant_id: str
    holder_id: str
    beneficial_owner_id: str
    reference: str = Field(default='', max_length=100)
    applied_date: date
    category: str = Field(default='Retail', max_length=40)
    lots: PositiveInt
    bid: Money
    block_confirmed: bool = False
    participant_bps: Bps = 4000
    owner_bps: Bps = 6000
    loss_participant_bps: Bps = 0
    agreement_reference: Reference | None = None
    loss_reference: Reference | None = None
    effective_date: date | None = None
    notes: str = Field(default='', max_length=5000)

    @model_validator(mode='after')
    def agreement_valid(self):
        if self.reference and len(self.reference) < 3:
            raise ValueError('Application reference must contain at least 3 characters')
        supplied = (self.agreement_reference, self.loss_reference, self.effective_date)
        if any(value is not None for value in supplied) and not all(value is not None for value in supplied):
            raise ValueError('Provide all agreement details, or leave them until a sale')
        if not any(value is not None for value in supplied) and self.model_fields_set.intersection(
                {'participant_bps', 'owner_bps', 'loss_participant_bps'}):
            raise ValueError('Do not specify sharing percentages without an agreement')
        if self.participant_bps + self.owner_bps != 10000:
            raise ValueError('Profit percentages must total exactly 100%')
        if self.effective_date and self.effective_date > self.applied_date:
            raise ValueError('Agreement must be effective on or before the application date')
        return self


class ApplicationBatchInput(Strict):
    request_id: UUID
    applications: list[ApplicationInput] = Field(min_length=1, max_length=100)


class ApplicationGroupUpdate(Strict):
    request_id: UUID
    ipo_id: str
    application_ids: list[str] = Field(min_length=1, max_length=100)
    action: Literal['not_allotted', 'review', 'block', 'unblock']
    date: date
    reference: str = Field(default='', max_length=250)
    confirmed: bool


class ReviewInput(Strict):
    status: Literal['Approved', 'Pending', 'Rejected']
    reference: str = Field(min_length=5, max_length=250)
    date: date


class StateInput(Strict):
    status: Literal['Submitted', 'Mandate Pending', 'Block Confirmed', 'Allotment Pending', 'Not Allotted', 'Rejected']
    block_amount: Money = '0'
    reference: Reference


class UnblockInput(Strict):
    date: date
    reference: Reference


class FinancialInput(Strict):
    date: date
    reference: Reference
    idempotency_key: str = Field(min_length=8, max_length=100)


class CapitalInput(FinancialInput):
    kind: Literal['Opening Capital', 'Additional Capital', 'Advance to Participant', 'Unused Funds Returned', 'Capital Returned', 'Brokerage / Charges', 'Other Adjustment']
    amount: Money
    participant_id: str | None = None
    application_id: str | None = None
    confirmed: bool = True


class CapitalBatchItem(Strict):
    participant_id: str
    amount: Money
    application_id: str | None = None


class CapitalBatchInput(Strict):
    request_id: UUID
    kind: Literal['Advance to Participant', 'Unused Funds Returned', 'Capital Returned']
    date: date
    reference: Reference
    confirmed: bool
    items: list[CapitalBatchItem] = Field(min_length=1, max_length=100)


class AllotmentInput(FinancialInput):
    quantity: PositiveInt
    actual_debit: Money
    purchase_charges: Money = '0'
    confirmed: bool


class SaleAgreement(Strict):
    participant_bps: Bps
    owner_bps: Bps
    loss_participant_bps: Bps
    effective_date: date
    agreement_reference: str = Field(default='', max_length=250)
    loss_reference: str = Field(default='', max_length=250)
    confirmed: bool

    @model_validator(mode='after')
    def validate_split(self):
        if self.participant_bps + self.owner_bps != 10000:
            raise ValueError('Profit percentages must total exactly 100%')
        if not self.confirmed:
            raise ValueError('Confirm the agreed profit and loss split')
        return self


class SaleInput(FinancialInput):
    application_id: str
    quantity: PositiveInt
    price: Money
    charges: Money = '0'
    agreement: SaleAgreement | None = None


class SettlementInput(FinancialInput):
    application_id: str
    amount: Money
    confirmed: bool


class PriceInput(Strict):
    price: Money
    timestamp: datetime


class ReceiptInput(FinancialInput):
    confirmed: bool


class ReverseInput(FinancialInput):
    reason: str = Field(min_length=10, max_length=1000)


class AccountInput(Strict):
    participant_id: str
    email: str = Field(min_length=5, max_length=254)
    password: Password = Field(min_length=MIN_PASSWORD_LENGTH, max_length=MAX_PASSWORD_LENGTH)
