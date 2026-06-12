"""Unit tests for AndroidTrezorUi passphrase handling."""

import pytest
from unittest.mock import Mock
from trezorlib import messages
from remotesigner.trezor_ui import (
    AndroidTrezorUi,
    ON_DEVICE_SENTINEL,
    PASSPHRASE_ON_DEVICE,
)


class TestGetPassphrase:
    """Tests for get_passphrase() with the new callback-based flow."""

    def test_on_device_when_callback_returns_sentinel(self):
        """The on-device sentinel from the callback means on-device entry."""
        callback = Mock()
        callback.requestPassphrase.return_value = ON_DEVICE_SENTINEL
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=True)
        assert result is PASSPHRASE_ON_DEVICE
        callback.requestPassphrase.assert_called_once_with(True)

    def test_empty_string_is_default_wallet_passphrase(self):
        """An empty string is NOT the sentinel: it selects the default wallet."""
        callback = Mock()
        callback.requestPassphrase.return_value = ""
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=True)
        assert result == ""

    def test_empty_string_is_valid_when_not_available_on_device(self):
        """Empty (default-wallet) passphrase works without on-device support."""
        callback = Mock()
        callback.requestPassphrase.return_value = ""
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=False)
        assert result == ""

    def test_host_passphrase_returned_as_string(self):
        """Non-empty string from callback is returned as the passphrase."""
        callback = Mock()
        callback.requestPassphrase.return_value = "my secret"
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=True)
        assert result == "my secret"

    def test_host_passphrase_when_not_available_on_device(self):
        """When on-device is not available, callback must provide a passphrase."""
        callback = Mock()
        callback.requestPassphrase.return_value = "typed on phone"
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=False)
        assert result == "typed on phone"
        callback.requestPassphrase.assert_called_once_with(False)

    def test_sentinel_raises_when_not_available_on_device(self):
        """On-device sentinel + no on-device support = error."""
        callback = Mock()
        callback.requestPassphrase.return_value = ON_DEVICE_SENTINEL
        ui = AndroidTrezorUi(callback)
        with pytest.raises(RuntimeError, match="not available"):
            ui.get_passphrase(available_on_device=False)

    def test_callback_exception_falls_back_to_on_device(self):
        """If callback raises, fall back to on-device when available."""
        callback = Mock()
        callback.requestPassphrase.side_effect = Exception("bridge error")
        ui = AndroidTrezorUi(callback)
        result = ui.get_passphrase(available_on_device=True)
        assert result is PASSPHRASE_ON_DEVICE

    def test_callback_exception_raises_when_no_on_device(self):
        """If callback raises and on-device not available, propagate error."""
        callback = Mock()
        callback.requestPassphrase.side_effect = Exception("bridge error")
        ui = AndroidTrezorUi(callback)
        with pytest.raises(RuntimeError, match="failed"):
            ui.get_passphrase(available_on_device=False)

    def test_no_callback_falls_back_to_on_device(self):
        """When no callback is provided, fall back to on-device."""
        ui = AndroidTrezorUi(callback=None)
        result = ui.get_passphrase(available_on_device=True)
        assert result is PASSPHRASE_ON_DEVICE

    def test_no_callback_raises_when_no_on_device(self):
        """When no callback and no on-device, raise error."""
        ui = AndroidTrezorUi(callback=None)
        with pytest.raises(RuntimeError):
            ui.get_passphrase(available_on_device=False)


class TestButtonRequestMessageContract:
    """
    The Android Signing screen classifies progress messages by substring
    (SigningStage.kt): every device-action prompt must mention "Trezor
    device" (or "on your Trezor") so the UI can show the confirm-on-device
    stage. If a message here is reworded, update SigningStage.kt and
    SigningStageTest in the same change.
    """

    ALL_CODES = [
        messages.ButtonRequestType.PinEntry,
        messages.ButtonRequestType.PassphraseEntry,
        messages.ButtonRequestType.ConfirmOutput,
        messages.ButtonRequestType.SignTx,
        messages.ButtonRequestType.Address,
        messages.ButtonRequestType.PublicKey,
        messages.ButtonRequestType.Warning,
        messages.ButtonRequestType.Success,
        messages.ButtonRequestType.ResetDevice,
        messages.ButtonRequestType.WipeDevice,
        messages.ButtonRequestType.Other,  # exercises the fallback branch
    ]

    @pytest.mark.parametrize("code", ALL_CODES)
    def test_every_button_request_message_carries_device_marker(self, code):
        callback = Mock()
        ui = AndroidTrezorUi(callback)
        ui.button_request(messages.ButtonRequest(code=code))
        callback.onStatus.assert_called_once()
        message = callback.onStatus.call_args[0][0]
        assert "Trezor device" in message or "on your Trezor" in message, (
            f"button_request message for {code!r} lost the device marker "
            f"the Signing screen matches on: {message!r}"
        )
