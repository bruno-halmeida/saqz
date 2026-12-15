ALTER TABLE notification_devices
    DROP CONSTRAINT notification_devices_platform_check,
    ADD CONSTRAINT notification_devices_platform_check CHECK (platform IN ('ANDROID', 'IOS', 'WEB'));
