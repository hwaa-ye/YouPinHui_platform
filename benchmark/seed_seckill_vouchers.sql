DELETE FROM `tb_seckill_voucher` WHERE `voucher_id` IN (7, 9);
DELETE FROM `tb_voucher` WHERE `id` IN (7, 9);

INSERT INTO `tb_voucher`
(`id`, `shop_id`, `title`, `sub_title`, `rules`, `pay_value`, `actual_value`, `type`, `status`, `create_time`, `update_time`)
VALUES
(7, 1, '压测秒杀券-单用户', '用于单用户并发压测', '仅用于本地压测', 100, 1000, 1, 1, NOW(), NOW()),
(9, 1, '压测秒杀券-多用户', '用于多用户并发压测', '仅用于本地压测', 100, 1000, 1, 1, NOW(), NOW());

INSERT INTO `tb_seckill_voucher`
(`voucher_id`, `stock`, `create_time`, `begin_time`, `end_time`, `update_time`)
VALUES
(7, 50, NOW(), '2024-01-01 00:00:00', '2037-12-31 23:59:59', NOW()),
(9, 500, NOW(), '2024-01-01 00:00:00', '2037-12-31 23:59:59', NOW());
